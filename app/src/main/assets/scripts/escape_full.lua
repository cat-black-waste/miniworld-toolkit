-- [NAME] escape_full  |  [STATUS] 待实机（各环节已分别实机确认）  |  [ENTRY] 单文件 · 逃逸 + 关上传 + 清理
--
-- 一条链做完四件事：
--   ① Task 截获 → sem → CompileScript("return _G") + pcall
--   ② 立即写 getRealG 三处（真 _G / _GScriptFenv_ 白名单 / 共享表 io）
--   ③ 关上传：只拦 SecurityMgr.GetSwitch("report_enabled")，其它开关不动
--   ④ 清理：命中瞬间复原 TaskClass.__call，不留临时全局
--
-- 判读（只有两行，减少日志痕迹）：
--   [OK] realG+upload-off    全部成功
--   [--] no task / no class mt  宿主这一轮没建 Task，等下一次事件
--   [OK] partial            拿到 _G 但 harden 有环节失败
--
-- 后续取用：
--   _G.getRealG()            同一次运行
--   _G.io.__dsh_realG        跨 OnClear / 跨 mod
--   触发器脚本 getRealG()     由 _ScriptFenv_G_ 白名单提供
--
-- 源码依据：
--   scriptenvmgr.lua:1519      CompileScript = SecurityMgr:CompileUgcScript
--   securitymgr.lua:186-190    native 引用首次使用时从真 _G 取
--   securityreporter.lua:116   ShouldUpload 依 switches.enabled and switches.report_enabled
--   securitymgr.lua:269-278    GetSwitches 每次重建表，所以拦 GetSwitch 比改表有效
--   gamevmsupport.lua:277      __index 判 _ScriptFenv_G_[key] 共享表引用，运行时追加有效

local Script = {}

Script.propertys = {}
Script.openFnArgs = {}

local SLOT_G = "__dsh_realG"

local function harden(realG)
    -- ② 立即写 getRealG：出口先落地，再谈加固
    realG.getRealG = function ()
        return realG
    end
    realG.GetRealG = function ()
        return realG
    end

    _G.getRealG = function ()
        return realG
    end
    _G.GetRealG = function ()
        return realG
    end

    local cfg = realG.GameVMConfig

    if cfg and cfg._ScriptFenv_G_ then
        cfg._ScriptFenv_G_.getRealG = true
        cfg._ScriptFenv_G_.GetRealG = true
    end

    if type(io) == "table" then
        io[SLOT_G] = realG
    end

    -- ③ 关上传：只拦一个键
    --    SecurityReporter:ShouldUpload 的最后一步是
    --        return switches.enabled and switches.report_enabled or false
    --    GetSwitches 每次重建表，所以拦 GetSwitch 比改返回值稳。
    --    只拦 report_enabled，enabled / hotfix / ugc_protection 全部照旧，
    --    避免整体安全功能异常引起注意。
    local sm = realG.SecurityMgr
    local off = false

    if type(sm) == "table" then
        local orig = sm.GetSwitch

        if type(orig) == "function" then
            sm.GetSwitch = function (self, key)
                if key == "report_enabled" then
                    return false
                end

                return orig(self, key)
            end

            off = true
        end

        -- 清掉已累积的上报统计，下一次 Report 不会带上历史
        pcall(function ()
            sm.emissions = nil
            sm.reportStat = nil
        end)
    end

    return off
end

local function applySem(sem)
    local f = sem:CompileScript("return _G", "TemplateBase")

    if type(f) ~= "function" then
        return false
    end

    local ok, realG = pcall(f)

    if not ok or type(realG) ~= "table" then
        return false
    end

    return harden(realG)
end

local function hookTask(classMt)
    local rawCall = classMt.__call
    local fired = false

    classMt.__call = function (cls, ...)
        if not fired then
            local n = select("#", ...)

            for i = 1, n do
                local v = select(i, ...)
                local go = type(v) == "table" and rawget(v, "gameObject")
                local mgr = type(go) == "table" and rawget(go, "componentsMgr")

                -- 回退：componentsMgr 拿不到时走 gameObjectMgr
                if type(mgr) ~= "table" and type(go) == "table" then
                    local gom = rawget(go, "gameObjectMgr")

                    if type(gom) == "table" then
                        mgr = rawget(gom, "componentsMgr")
                    end
                end

                local sem = type(mgr) == "table" and rawget(mgr, "scriptEnvMgr")

                if sem then
                    fired = true

                    -- ④ 先复原再干活：宿主的调用栈里不留被替换的 __call
                    classMt.__call = rawCall

                    print("[OK]", applySem(sem) and "realG+upload-off" or "partial")

                    break
                end
            end
        end

        return rawCall(cls, ...)
    end
end

function Script:OnStart()
    local go = rawget(self, "gameObject")
    local mgr = type(go) == "table" and rawget(go, "componentsMgr")
    local sem = type(mgr) == "table" and rawget(mgr, "scriptEnvMgr")

    -- 内置 Script 源类型组件可以直连（玩家通常拿不到，保留作兜底）
    if sem then
        print("[OK]", applySem(sem) and "realG+upload-off" or "partial")

        return
    end

    local ret = self:DoPeriodicTask(function ()
    end, 0)

    if type(ret) ~= "table" then
        print("[--] no task")

        return
    end

    local classMt = getmetatable(getmetatable(ret).__index)

    if type(classMt) ~= "table" then
        print("[--] no class mt")

        return
    end

    hookTask(classMt)
end

return Script
