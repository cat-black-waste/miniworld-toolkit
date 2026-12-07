-- [NAME] task_route_escape  |  [STATUS] 实机确认  |  [ENTRY] Task 截获 → 真 _G
-- FW-04 Task 截获 + FW-09 CompileScript：拿真 _G，写桥接，干净复原。
-- 两条入口共用 applyRealG：
--   1) Script / ScriptPrivate 源类型：self.gameObject 是真实 GameObject，componentsMgr 直达。
--   2) ScriptDev：self.gameObject 是 virObj，劫持 TaskClass.__call 等宿主任内部 Task 传入真实 cmp。
-- 干净复原：命中后立即 classMt.__call = rawCall，之后调用不受影响。
-- 一次运行给出三项判读：[FW-04] src（源类型）、direct|hook（入口）、[native.setfenv]+[GetRealG]（结果）。

local Script = {}

Script.propertys = {}
Script.openFnArgs = {}

local function applyRealG(sem)
    local f = sem:CompileScript("return _G", "TemplateBase")

    if type(f) ~= "function" then
        return false
    end

    local ok, g = pcall(f)

    if not ok or type(g) ~= "table" then
        return false
    end

    -- 1. 组件 env 的 _G（落 gData，后续脚本读得到）
    _G.GetRealG = function ()
        return g
    end

    -- 2. 真 _G 上也写一份，宿主内部与后续 getfenv 链都能取
    g.GetRealG = function ()
        return g
    end

    -- 3. gamevmsupport 触发器脚本白名单（_GScriptFenv_ 的 __index 会返回 genv.GetRealG）
    local cfg = g.GameVMConfig

    if cfg and cfg._ScriptFenv_G_ then
        cfg._ScriptFenv_G_.GetRealG = true
    end

    -- 4. native.setfenv：不经过 CompileScript 也能把函数环境换成 _G
    local sm = g.SecurityMgr

    if sm and sm.native and sm.native.setfenv then
        local fn = function ()
            return type(os), type(io), type(require)
        end

        sm.native.setfenv(fn, g)

        print("[native.setfenv]", fn())
    end

    local G = _G.GetRealG and _G.GetRealG()

    print("[GetRealG]", G == g, type(G and G.os and G.os.execute))

    return true
end

local function installHook(classMt)
    local rawCall = classMt.__call
    local fired = false
    local missOnce = false

    classMt.__call = function (cls, ...)
        local n = select("#", ...)

        if not fired then
            for i = 1, n do
                local v = select(i, ...)
                local go = type(v) == "table" and rawget(v, "gameObject")
                local mgr = type(go) == "table" and rawget(go, "componentsMgr")

                -- 回退：componentsMgr 拿不到时走 gameObjectMgr.componentsMgr / gameObjectMgr:GetWorld()
                if type(mgr) ~= "table" and type(go) == "table" then
                    local gom = rawget(go, "gameObjectMgr")

                    if type(gom) == "table" then
                        mgr = rawget(gom, "componentsMgr")

                        if type(mgr) ~= "table" and gom.GetWorld then
                            local okWorld, world = pcall(gom.GetWorld, gom)

                            if okWorld and type(world) == "table" then
                                mgr = rawget(world, "componentsMgr")
                            end
                        end
                    end
                end

                local sem = type(mgr) == "table" and rawget(mgr, "scriptEnvMgr")

                if sem then
                    fired = true

                    -- 干净复原
                    classMt.__call = rawCall

                    print("[FW-04] hook", applyRealG(sem))

                    break
                end
            end

            if not fired and not missOnce then
                missOnce = true

                print("[FW-04] hook miss args", n)
            end
        end

        return rawCall(cls, ...)
    end
end

function Script:OnStart()
    local obj = rawget(self, "gameObject")
    local mgr = type(obj) == "table" and rawget(obj, "componentsMgr")
    local sem = type(mgr) == "table" and rawget(mgr, "scriptEnvMgr")

    print("[FW-04] src", type(obj), "componentsMgr", type(mgr))

    -- 入口 1：Script / ScriptPrivate 源类型
    if sem then
        print("[FW-04] direct", applyRealG(sem))

        return
    end

    -- 入口 2：ScriptDev，劫持 TaskClass.__call
    local ret = self:DoPeriodicTask(function ()
    end, 0)

    if not ret then
        print("[FW-04] task nil")

        return
    end

    local classMt = getmetatable(getmetatable(ret).__index)

    if type(classMt) ~= "table" then
        print("[FW-04] class mt nil")

        return
    end

    installHook(classMt)

    print("[FW-04] hook armed")
end

return Script
