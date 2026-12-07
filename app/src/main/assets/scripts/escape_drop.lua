-- [NAME] escape_drop  |  [STATUS] 实机确认（单文件整体跑通）  |  [ENTRY] 单文件 · Task 截获 · 无需外部操作
--
-- 一把梭：组件脚本粘进编辑器就能跑，不需要改文件、不需要 dev 环境、不需要任何前置。
-- 流程：判源类型 → 能直连就直连，否则劫持 TaskClass.__call → 拿真 _G
--       → 写 GetRealG 三处 → native.setfenv → 落共享表（OnClear 后仍在）→ 干净复原
--
-- 判读（看日志顺序）：
--   [E1] src,table,mgr,nil        ScriptDev，走劫持
--   [E2] armed                    劫持已装，等宿主建 Task
--   [E3] hit                      截获命中（没命中就只有 armed，说明宿主没建 Task）
--   [E4] realG,table,function     拿到真 _G，os.execute 是 function
--   [E5] getRealG,true            组件 env 的 GetRealG 读得回同一张表
--   [E6] setfenv,table,table,function    native.setfenv 生效
--   [E8] os.execute,function      执行原语可用
--   [E9] OK,<label>               **整体成功**
--
-- 成功判据：出现 [E9] OK。出现后 `_G.GetRealG()` 与 `_G.io.__dsh_realG` 都返回真 _G。

local Script = {}

Script.propertys = {}
Script.openFnArgs = {}

local SLOT_G = "__dsh_realG"
local SLOT_A = "__dsh_realG_arr"
local PROVE_FILE = false      -- 改成 true 会额外写一张 /sdcard 下的证明文件

local function installG(realG)
    -- 1. 组件 env 的 _G（走 gData，同一次运行内可读）
    _G.GetRealG = function ()
        return realG
    end

    -- 2. 真 _G 上写一份
    realG.GetRealG = function ()
        return realG
    end

    -- 3. gamevmsupport 触发器脚本白名单
    local cfg = realG.GameVMConfig

    if cfg and cfg._ScriptFenv_G_ then
        cfg._ScriptFenv_G_.GetRealG = true
    end

    -- 4. 落共享表：io 来自 envOfficial，不受 OnClear 重置，跨 mod 可读
    if type(io) == "table" then
        io[SLOT_G] = realG

        -- 5. VarArray 包装（实机确认过原样引用）
        local D = Data

        if D and D.Array and D.Array.CreateTmpArray then
            local okArr, arr = pcall(D.Array.CreateTmpArray, D.Array, 32, { realG })

            if okArr and arr then
                io[SLOT_A] = arr
            end
        end
    end

    return _G.GetRealG and _G.GetRealG() == realG
end

local function prove(realG)
    -- native.setfenv：不经过 CompileScript 的第二条执行方式
    local sm = realG.SecurityMgr

    if sm and sm.native and sm.native.setfenv then
        local fn = function ()
            return type(os), type(io), type(require)
        end

        sm.native.setfenv(fn, realG)

        print("[E6] setfenv", fn())
    else
        print("[E6] setfenv missing")
    end

    print("[E8] os.execute", type(realG.os and realG.os.execute))

    if PROVE_FILE and type(io.open) == "function" then
        local f = io.open("/sdcard/Download/DSH-Go/escape_drop_ok.txt", "w")

        if f then
            f:write("escape_drop ok")
            f:close()

            print("[E7] write", true)
        end
    end
end

local function applySem(sem, label)
    local f = sem:CompileScript("return _G", "TemplateBase")

    if type(f) ~= "function" then
        print("[E3] compile fail")

        return false
    end

    local ok, realG = pcall(f)

    if not ok or type(realG) ~= "table" then
        print("[E3] pcall fail")

        return false
    end

    print("[E4] realG", type(realG), type(realG.os and realG.os.execute))
    print("[E5] getRealG", installG(realG))
    prove(realG)

    print("[E9] OK", label)

    return true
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

                    -- 干净复原：命中后立刻还原，之后宿主调用不受影响
                    classMt.__call = rawCall

                    print("[E3] hit")
                    applySem(sem, "hook")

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

    print("[E1] src", type(go), "mgr", type(mgr))

    -- 直连（只在内置 Script 源类型组件上成立）
    if sem then
        print("[E2] direct")
        applySem(sem, "direct")

        return
    end

    -- 常态：劫持 Task 构造
    local ret = self:DoPeriodicTask(function ()
    end, 0)

    if type(ret) ~= "table" then
        print("[E2] no task")

        return
    end

    local classMt = getmetatable(getmetatable(ret).__index)

    if type(classMt) ~= "table" then
        print("[E2] no class mt")

        return
    end

    hookTask(classMt)

    print("[E2] armed")
end

return Script
