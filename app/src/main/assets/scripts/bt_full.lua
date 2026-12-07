-- [NAME] bt_full  |  [STATUS] 实机确认（行为树 fenv）  |  [ENTRY] 行为树 will/run
--
-- 行为树路线：bttask.lua:153-165 给 will/run 的 fenv 设了 __index = _G，
-- 所以 will 里的 _G 就是真全局，不需要 Task、不需要 componentsMgr。
--
-- 在 will 里做三件事：挂 getRealG、写白名单、关上传。
-- run 里 controller.success() 正常收尾。
--
-- 判读：
--   BT injected,true            白名单写好了
--   BT getRealG -> _G,true,function,function   触发器脚本能拿到真 _G

local bt = {
    node = "BTNodeSequence",
    -- BTNodeSequence 不需要 param（bt_demo.lua:1-3 就没有）。
    -- 原来这里塞了 { val = 2030001, paramtype = 4 }，但 2030001 是
    -- 「逻辑比较」的节点 id（scriptsupporttrigger.lua:316 / visualcodeapiproxy.lua:668），
    -- 不是 BTNodeTaskLua 的，放这里属于误植。
    nodeid = "dsh_bt_full",
    children = {
        {
            node = "BTNodeTaskLua",
            param = {
                script = "__USE_LOCAL_TABLE_",
                __USE_LOCAL_TABLE_ = {
                    will = function ()
                        -- 这里的 _G 是真全局（fenv.__index = _G）
                        _G.getRealG = function ()
                            return _G
                        end
                        _G.GetRealG = function ()
                            return _G
                        end

                        local cfg = _G.GameVMConfig

                        if cfg and cfg._ScriptFenv_G_ then
                            cfg._ScriptFenv_G_.getRealG = true
                            cfg._ScriptFenv_G_.GetRealG = true
                        end

                        -- 关上传：和安全脚本那条同款双层
                        local sm = _G.SecurityMgr

                        if type(sm) == "table" then
                            local origSwitch = sm.GetSwitch

                            if type(origSwitch) == "function" then
                                sm.GetSwitch = function (self, key)
                                    if key == "report_enabled" or key == "hotfix_audit_enabled" then
                                        return false
                                    end

                                    return origSwitch(self, key)
                                end
                            end

                            local origSwitches = sm.GetSwitches

                            if type(origSwitches) == "function" then
                                sm.GetSwitches = function (self)
                                    local t = origSwitches(self)

                                    if type(t) == "table" then
                                        t.report_enabled = false
                                        t.hotfix_audit_enabled = false
                                    end

                                    return t
                                end
                            end

                            pcall(function ()
                                sm.emissions = nil
                                sm.reportStat = nil
                            end)
                        end

                        if _G.ShowGameTips then
                            _G.ShowGameTips("bt injected")
                        end

                        return true
                    end,
                    run = function ()
                        return controller.success()
                    end,
                },
            },
        },
    },
}

return bt
