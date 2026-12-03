-- ============================================================
-- BRINELAND SILENT AIM (CRASH-SAFE: PLAYER + NPC)
-- Covers Gun, Sword, M1 & Skills (Z/X/C/V/F)
-- No camera snap, no auto-fire, no getrawmetatable mutation.
-- ============================================================
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local Workspace = game:GetService("Workspace")
local UserInputService = game:GetService("UserInputService")

local LocalPlayer = Players.LocalPlayer
local PlayerGui = LocalPlayer:WaitForChild("PlayerGui")

local SKILL_KEYS = { Z = true, X = true, C = true, V = true, F = true }
local isCaller = (type(checkcaller) == "function") and checkcaller or function() return false end

local Theme = {
    Bg      = Color3.fromRGB(16, 16, 20),
    Card    = Color3.fromRGB(26, 26, 32),
    CardAlt = Color3.fromRGB(38, 36, 48),
    Accent  = Color3.fromRGB(138, 92, 246),
    OnGreen = Color3.fromRGB(64, 150, 104),
    Text    = Color3.fromRGB(245, 245, 250),
    SubText = Color3.fromRGB(175, 172, 190),
    Border  = Color3.fromRGB(72, 66, 94),
}

local env = (type(getgenv) == "function" and getgenv()) or _G
if type(env.BrinelandSafeSilentCleanup) == "function" then
    pcall(env.BrinelandSafeSilentCleanup)
end

local oldGui = PlayerGui:FindFirstChild("BrinelandSafeSilentGui")
if oldGui then
    oldGui:Destroy()
end

local state = env.BrinelandSafeSilentState
if type(state) ~= "table" then
    state = {
        PlayerAim     = false,
        NpcAim        = false,
        Range         = 250,
        TargetPart    = "Head",
        HookInstalled = false,
        HookStatus    = "Ready on toggle",
        CachedPart    = nil,
        LastScan      = 0,
    }
    env.BrinelandSafeSilentState = state
else
    state.PlayerAim = false
    state.NpcAim = false
end

local function getShootEvent()
    if state.ShootEvent and state.ShootEvent.Parent then
        return state.ShootEvent
    end
    local modules = ReplicatedStorage:FindFirstChild("Modules")
    local net = modules and modules:FindFirstChild("Net")
    local ev = net and net:FindFirstChild("RE/ShootGunEvent")
    state.ShootEvent = ev
    return ev
end

-- ============================================================
-- TARGET FINDERS (NEAREST PLAYER & NEAREST NPC)
-- ============================================================
local function getCharacterAimPart(model)
    if not model or not model:IsA("Model") or model == LocalPlayer.Character then
        return nil, nil
    end
    local hum = model:FindFirstChildOfClass("Humanoid")
    if not hum or hum.Health <= 0 then
        return nil, nil
    end
    local root = model:FindFirstChild("HumanoidRootPart")
    if not root or not root:IsA("BasePart") then
        return nil, nil
    end
    local part = model:FindFirstChild(state.TargetPart)
    if not part or not part:IsA("BasePart") then
        part = root
    end
    return part, root
end

local function findNearestPlayer(myRoot, maxDist)
    local bestPart = nil
    local best = maxDist
    for _, plr in ipairs(Players:GetPlayers()) do
        if plr ~= LocalPlayer and plr.Character then
            local part, root = getCharacterAimPart(plr.Character)
            if part and root then
                local d = (root.Position - myRoot.Position).Magnitude
                if d <= best then
                    best = d
                    bestPart = part
                end
            end
        end
    end
    return bestPart
end

local function findNearestNpc(myRoot, maxDist)
    local playerChars = {}
    for _, plr in ipairs(Players:GetPlayers()) do
        if plr.Character then
            playerChars[plr.Character] = true
        end
    end

    local bestPart = nil
    local best = maxDist

    local function checkContainer(container)
        if not container then return end
        for _, child in ipairs(container:GetChildren()) do
            if child:IsA("Model") and not playerChars[child] then
                local part, root = getCharacterAimPart(child)
                if part and root then
                    local d = (root.Position - myRoot.Position).Magnitude
                    if d <= best then
                        best = d
                        bestPart = part
                    end
                end
            end
        end
    end

    checkContainer(Workspace)
    checkContainer(Workspace:FindFirstChild("HurtEffect"))
    return bestPart
end

local function getTargetPart()
    if not (state.PlayerAim or state.NpcAim) then
        return nil
    end

    local now = os.clock()
    if state.CachedPart and state.CachedPart.Parent and (now - state.LastScan) < 0.08 then
        local hum = state.CachedPart.Parent:FindFirstChildOfClass("Humanoid")
        if hum and hum.Health > 0 then
            return state.CachedPart
        end
    end

    state.LastScan = now
    local myChar = LocalPlayer.Character
    local myRoot = myChar and myChar:FindFirstChild("HumanoidRootPart")
    if not myRoot or not myRoot:IsA("BasePart") then
        state.CachedPart = nil
        return nil
    end

    local chosen = nil
    if state.PlayerAim then
        chosen = findNearestPlayer(myRoot, state.Range)
    end
    if not chosen and state.NpcAim then
        chosen = findNearestNpc(myRoot, state.Range)
    end

    state.CachedPart = chosen
    return chosen
end

-- ============================================================
-- SAFE REMOTE REDIRECTION (GUN + SKILLS Z/X/C/V/F + WEAPON/M1)
-- ============================================================
local function isOwnedByLocalChar(inst)
    local char = LocalPlayer.Character
    return char ~= nil and typeof(inst) == "Instance" and inst:IsDescendantOf(char)
end

local function isRelevantCall(remote, method, args)
    if typeof(remote) ~= "Instance" or args.n == 0 then
        return false
    end

    local nameLower = string.lower(remote.Name or "")
    if nameLower == "equipevent" then
        return false
    end

    if method == "InvokeServer" and remote:IsA("RemoteFunction") then
        local first = args[1]
        if type(first) == "string" and SKILL_KEYS[string.upper(first)] then
            return true
        end
        if isOwnedByLocalChar(remote) then
            for i = 1, args.n do
                local t = typeof(args[i])
                if t == "Vector3" or t == "CFrame" then
                    return true
                end
            end
        end
    elseif method == "FireServer" and remote:IsA("RemoteEvent") then
        if isOwnedByLocalChar(remote) or nameLower:find("attack", 1, true) then
            for i = 1, args.n do
                local t = typeof(args[i])
                if t == "Vector3" or t == "CFrame" then
                    return true
                end
            end
        end
    end

    return false
end

local function redirectArgs(args, targetPos)
    local changed = false
    for i = 1, args.n do
        local v = args[i]
        local t = typeof(v)
        if t == "Vector3" then
            args[i] = targetPos
            changed = true
        elseif t == "CFrame" then
            local _, _, _, r00, r01, r02, r10, r11, r12, r20, r21, r22 = v:GetComponents()
            args[i] = CFrame.new(targetPos.X, targetPos.Y, targetPos.Z, r00, r01, r02, r10, r11, r12, r20, r21, r22)
            changed = true
        end
    end
    return changed
end

local function installSafeHook()
    if state.HookInstalled then
        return true
    end

    if type(hookmetamethod) ~= "function" or type(getnamecallmethod) ~= "function" then
        state.HookStatus = "Executor missing hookmetamethod/getnamecallmethod"
        return false
    end

    local oldNamecall
    local callback = function(self, ...)
        if (state.PlayerAim or state.NpcAim) and not isCaller() then
            local method = getnamecallmethod()
            if method == "FireServer" or method == "InvokeServer" then
                local shootEv = getShootEvent()
                local args = table.pack(...)

                if shootEv and self == shootEv and method == "FireServer" then
                    if typeof(args[1]) == "Vector3" then
                        local ok, targetPart = pcall(getTargetPart)
                        if ok and targetPart and targetPart.Parent then
                            args[1] = targetPart.Position
                            return oldNamecall(self, table.unpack(args, 1, args.n))
                        end
                    end
                elseif isRelevantCall(self, method, args) then
                    local ok, targetPart = pcall(getTargetPart)
                    if ok and targetPart and targetPart.Parent and redirectArgs(args, targetPart.Position) then
                        return oldNamecall(self, table.unpack(args, 1, args.n))
                    end
                end
            end
        end

        return oldNamecall(self, ...)
    end

    if type(newcclosure) == "function" then
        callback = newcclosure(callback)
    end

    local ok, err = pcall(function()
        oldNamecall = hookmetamethod(game, "__namecall", callback)
    end)

    if not ok or not oldNamecall then
        state.HookStatus = "Hook failed: " .. tostring(err)
        return false
    end

    state.HookInstalled = true
    state.HookStatus = "Crash-safe hook active (No Camera Snap)"
    return true
end

-- ============================================================
-- GUI (2 BUTTONS: NEAREST PLAYER + NEAREST NPC)
-- ============================================================
local connections = {}
local function connect(signal, cb)
    local c = signal:Connect(cb)
    table.insert(connections, c)
    return c
end

local function round(obj, radius)
    local c = Instance.new("UICorner")
    c.CornerRadius = UDim.new(0, radius)
    c.Parent = obj
end

local function stroke(obj, color, thickness)
    local s = Instance.new("UIStroke")
    s.Color = color or Theme.Border
    s.Thickness = thickness or 1
    s.ApplyStrokeMode = Enum.ApplyStrokeMode.Border
    s.Parent = obj
    return s
end

local gui = Instance.new("ScreenGui")
gui.Name = "BrinelandSafeSilentGui"
gui.ResetOnSpawn = false
gui.Parent = PlayerGui

local main = Instance.new("Frame")
main.Size = UDim2.fromOffset(316, 224)
main.Position = UDim2.fromOffset(20, 75)
main.BackgroundColor3 = Theme.Bg
main.BorderSizePixel = 0
main.Parent = gui
round(main, 12)
stroke(main, Theme.Accent, 1.25)

local title = Instance.new("TextLabel")
title.Size = UDim2.new(1, -48, 0, 38)
title.Position = UDim2.fromOffset(12, 0)
title.BackgroundTransparency = 1
title.Text = "Brineland Silent Aim"
title.TextColor3 = Theme.Text
title.TextSize = 15
title.Font = Enum.Font.GothamBold
title.TextXAlignment = Enum.TextXAlignment.Left
title.Active = true
title.Parent = main

local close = Instance.new("TextButton")
close.Size = UDim2.fromOffset(26, 26)
close.Position = UDim2.new(1, -34, 0, 6)
close.BackgroundColor3 = Theme.Card
close.BorderSizePixel = 0
close.Text = "×"
close.TextSize = 18
close.Font = Enum.Font.GothamBold
close.TextColor3 = Theme.Text
close.Parent = main
round(close, 8)
stroke(close, Theme.Border, 1)

local playerBtn = Instance.new("TextButton")
playerBtn.Size = UDim2.new(1, -24, 0, 36)
playerBtn.Position = UDim2.fromOffset(12, 42)
playerBtn.BorderSizePixel = 0
playerBtn.TextSize = 12
playerBtn.Font = Enum.Font.GothamBold
playerBtn.TextColor3 = Theme.Text
playerBtn.Parent = main
round(playerBtn, 9)

local npcBtn = Instance.new("TextButton")
npcBtn.Size = UDim2.new(1, -24, 0, 36)
npcBtn.Position = UDim2.fromOffset(12, 84)
npcBtn.BorderSizePixel = 0
npcBtn.TextSize = 12
npcBtn.Font = Enum.Font.GothamBold
npcBtn.TextColor3 = Theme.Text
npcBtn.Parent = main
round(npcBtn, 9)

local partBtn = Instance.new("TextButton")
partBtn.Size = UDim2.new(1, -24, 0, 32)
partBtn.Position = UDim2.fromOffset(12, 126)
partBtn.BackgroundColor3 = Theme.Card
partBtn.BorderSizePixel = 0
partBtn.TextSize = 11.5
partBtn.Font = Enum.Font.Gotham
partBtn.TextColor3 = Theme.Text
partBtn.Parent = main
round(partBtn, 9)
stroke(partBtn, Theme.Border, 1)

local status = Instance.new("TextLabel")
status.Size = UDim2.new(1, -24, 0, 52)
status.Position = UDim2.fromOffset(12, 164)
status.BackgroundTransparency = 1
status.TextColor3 = Theme.SubText
status.TextSize = 10.5
status.Font = Enum.Font.Gotham
status.TextWrapped = true
status.TextXAlignment = Enum.TextXAlignment.Left
status.TextYAlignment = Enum.TextYAlignment.Top
status.Parent = main

local function refreshUi()
    playerBtn.Text = state.PlayerAim and "NEAREST PLAYER AIM: ON" or "NEAREST PLAYER AIM: OFF"
    playerBtn.BackgroundColor3 = state.PlayerAim and Theme.OnGreen or Theme.CardAlt

    npcBtn.Text = state.NpcAim and "NEAREST NPC AIM: ON" or "NEAREST NPC AIM: OFF"
    npcBtn.BackgroundColor3 = state.NpcAim and Theme.OnGreen or Theme.CardAlt

    partBtn.Text = "Hit Part: " .. (state.TargetPart == "Head" and "Head" or "Body")

    local modeText = (state.PlayerAim or state.NpcAim) and "Active" or "Off"
    status.Text = string.format("Status: %s • %d studs\n%s", modeText, state.Range, state.HookStatus)
end

connect(playerBtn.MouseButton1Click, function()
    if not state.PlayerAim then
        if installSafeHook() then
            state.PlayerAim = true
            state.CachedPart = nil
        end
    else
        state.PlayerAim = false
        state.CachedPart = nil
    end
    refreshUi()
end)

connect(npcBtn.MouseButton1Click, function()
    if not state.NpcAim then
        if installSafeHook() then
            state.NpcAim = true
            state.CachedPart = nil
        end
    else
        state.NpcAim = false
        state.CachedPart = nil
    end
    refreshUi()
end)

connect(partBtn.MouseButton1Click, function()
    state.TargetPart = (state.TargetPart == "Head") and "HumanoidRootPart" or "Head"
    state.CachedPart = nil
    refreshUi()
end)

local dragging, dragInput, dragStart, frameStart = false, nil, nil, nil
connect(title.InputBegan, function(input)
    if input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch then
        dragging = true
        dragInput = input
        dragStart = input.Position
        frameStart = main.Position
    end
end)
connect(UserInputService.InputChanged, function(input)
    if not dragging or not dragInput then return end
    local same = input == dragInput or (dragInput.UserInputType == Enum.UserInputType.MouseButton1 and input.UserInputType == Enum.UserInputType.MouseMovement)
    if same then
        local delta = input.Position - dragStart
        main.Position = UDim2.new(frameStart.X.Scale, frameStart.X.Offset + delta.X, frameStart.Y.Scale, frameStart.Y.Offset + delta.Y)
    end
end)
connect(UserInputService.InputEnded, function(input)
    if input == dragInput then
        dragging = false
        dragInput = nil
    end
end)

local cleaned = false
local function cleanup()
    if cleaned then return end
    cleaned = true
    state.PlayerAim = false
    state.NpcAim = false
    state.CachedPart = nil
    for _, c in ipairs(connections) do
        pcall(function() c:Disconnect() end)
    end
    table.clear(connections)
    if env.BrinelandSafeSilentCleanup == cleanup then
        env.BrinelandSafeSilentCleanup = nil
    end
    if gui and gui.Parent then
        gui:Destroy()
    end
end

env.BrinelandSafeSilentCleanup = cleanup
connect(close.MouseButton1Click, cleanup)
connect(gui.Destroying, cleanup)

refreshUi()
