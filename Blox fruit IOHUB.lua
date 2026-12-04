-- BRINELAND SILENT AIM (NPC targets only) | Brineland UI
repeat task.wait(0.25) until game:IsLoaded() and game:GetService("Players").LocalPlayer

local lib = (function()
    -- ============================================================
    -- BRINELAND UI (drop-in replacement for the Banana UI library)
    -- Same API: CreateWindow / AddTab / AddLeftGroupbox / AddToggle /
    -- AddButton / AddDropdown / AddSlider / AddInput / AddLabel / Notify
    -- ============================================================
    local Players = game:GetService("Players")
    local TweenService = game:GetService("TweenService")
    local UserInputService = game:GetService("UserInputService")
    local LocalPlayer = Players.LocalPlayer
    local PlayerGui = LocalPlayer:WaitForChild("PlayerGui")

    local Theme = {
        Black      = Color3.fromRGB(10, 10, 12),
        DarkGray   = Color3.fromRGB(24, 24, 28),
        MidGray    = Color3.fromRGB(46, 46, 54),
        BorderGray = Color3.fromRGB(125, 125, 136),
        SubText    = Color3.fromRGB(180, 180, 190),
        White      = Color3.fromRGB(255, 255, 255),
    }
    local FANCY_FONT = Enum.Font.Fondamento
    local BODY_FONT  = Enum.Font.GothamBold
    local GUI_NAME   = "BrinelandSilentAim"

    local lib = {}
    local connections = {}
    local alive = true
    local closeHooks = {}

    -- ===== settings persistence (executor file storage) =====
    local HttpService = game:GetService("HttpService")
    local SAVE_FOLDER = "Brineland_SilentAim"
    local SAVE_FILE = SAVE_FOLDER .. "/Settings.json"
    local canFile = type(writefile) == "function" and type(readfile) == "function" and type(isfile) == "function"
    local saved, dirty = {}, false
    if canFile then
        pcall(function()
            if type(makefolder) == "function" and type(isfolder) == "function" and not isfolder(SAVE_FOLDER) then
                makefolder(SAVE_FOLDER)
            end
            if isfile(SAVE_FILE) then
                local data = HttpService:JSONDecode(readfile(SAVE_FILE))
                if type(data) == "table" then saved = data end
            end
        end)
    end
    local autoLoad = saved["__autoload"] ~= false
    local function persist(key, value)
        if key == nil then return end
        saved[key] = value
        dirty = true
    end
    local function flush()
        if not canFile then return false end
        local ok = pcall(function() writefile(SAVE_FILE, HttpService:JSONEncode(saved)) end)
        if ok then dirty = false end
        return ok
    end
    local function restored(key)
        if autoLoad and key ~= nil then return saved[key] end
        return nil
    end
    lib.CanSave = canFile
    function lib.GetSetting(key, default)
        local v = saved[key]
        if v == nil then return default end
        return v
    end
    function lib.SetSetting(key, value) persist(key, value) end
    function lib.FlushSettings() return flush() end
    function lib.ResetSettings()
        saved = {}; dirty = false
        if canFile then pcall(function() writefile(SAVE_FILE, "{}") end) end
    end
    function lib.OnClose(fn) closeHooks[#closeHooks + 1] = fn end
    task.spawn(function()
        while alive do
            task.wait(2)
            if dirty then flush() end
        end
    end)
    local function track(c) connections[#connections + 1] = c; return c end

    local function make(class, props, parent)
        local inst = Instance.new(class)
        for k, v in pairs(props or {}) do inst[k] = v end
        if parent then inst.Parent = parent end
        return inst
    end
    local function corner(parent, radius)
        return make("UICorner", { CornerRadius = radius or UDim.new(0, 8) }, parent)
    end
    local function stroke(parent, thickness, transparency)
        return make("UIStroke", {
            Color = Theme.White,
            Thickness = thickness or 1,
            Transparency = transparency or 0.2,
            ApplyStrokeMode = Enum.ApplyStrokeMode.Border,
        }, parent)
    end
    local function pad(parent, t, b, l, r)
        return make("UIPadding", {
            PaddingTop = UDim.new(0, t or 0), PaddingBottom = UDim.new(0, b or 0),
            PaddingLeft = UDim.new(0, l or 0), PaddingRight = UDim.new(0, r or 0),
        }, parent)
    end
    local function list(parent, gap)
        return make("UIListLayout", {
            Padding = UDim.new(0, gap or 6),
            SortOrder = Enum.SortOrder.LayoutOrder,
        }, parent)
    end
    local function tween(inst, t, props)
        local ok, tw = pcall(function()
            return TweenService:Create(inst, TweenInfo.new(t, Enum.EasingStyle.Quint, Enum.EasingDirection.Out), props)
        end)
        if ok and tw then tw:Play() end
    end
    local function safe(fn, ...)
        if type(fn) ~= "function" then return end
        local args = table.pack(...)
        task.spawn(function()
            local ok, err = pcall(fn, table.unpack(args, 1, args.n))
            if not ok then warn("[BRINELAND UI] " .. tostring(err)) end
        end)
    end
    local function splitArgs(a, b)
        if type(a) == "table" then return nil, a end
        return a, b or {}
    end

    local function makeDraggable(guiObject, handle)
        handle = handle or guiObject
        local dragging, dragInput, dragStart, startPos = false, nil, nil, nil
        track(handle.InputBegan:Connect(function(input)
            if not dragging and (input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch) then
                dragging = true; dragInput = input; dragStart = input.Position; startPos = guiObject.Position
            end
        end))
        track(UserInputService.InputChanged:Connect(function(input)
            if not dragging then return end
            local same = input == dragInput or (dragInput.UserInputType == Enum.UserInputType.MouseButton1 and input.UserInputType == Enum.UserInputType.MouseMovement)
            if same then
                local d = input.Position - dragStart
                guiObject.Position = UDim2.new(startPos.X.Scale, startPos.X.Offset + d.X, startPos.Y.Scale, startPos.Y.Offset + d.Y)
            end
        end))
        track(UserInputService.InputEnded:Connect(function(input)
            if input == dragInput then dragging = false; dragInput = nil end
        end))
    end

    -- remove any previous copy
    pcall(function()
        local old = PlayerGui:FindFirstChild(GUI_NAME)
        if old then old:Destroy() end
    end)

    local ScreenGui = make("ScreenGui", {
        Name = GUI_NAME, ResetOnSpawn = false, ZIndexBehavior = Enum.ZIndexBehavior.Sibling,
    }, PlayerGui)

    local Main, Body, TabList, Pages, FloatBtn
    local activePage
    local window = {}
    local function setScroll(enabled)
        if activePage then pcall(function() activePage.ScrollingEnabled = enabled end) end
    end

    -- ============================================================
    -- NOTIFICATIONS
    -- ============================================================
    local toastHolder = make("Frame", {
        BackgroundTransparency = 1, AnchorPoint = Vector2.new(1, 0),
        Position = UDim2.new(1, -12, 0, 12), Size = UDim2.fromOffset(240, 400), ZIndex = 50,
    }, ScreenGui)
    list(toastHolder, 6)

    function lib:Notify(opts)
        opts = opts or {}
        local toast = make("Frame", {
            Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
            BackgroundColor3 = Theme.Black, BackgroundTransparency = 0.06, BorderSizePixel = 0, ZIndex = 51,
        }, toastHolder)
        corner(toast, UDim.new(0, 10)); stroke(toast, 1.25, 0)
        pad(toast, 8, 8, 10, 10)
        local inner = make("Frame", { BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y, ZIndex = 52 }, toast)
        list(inner, 2)
        make("TextLabel", {
            BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 18), Text = tostring(opts.Title or "Brineland"),
            TextColor3 = Theme.White, Font = FANCY_FONT, TextSize = 16, TextXAlignment = Enum.TextXAlignment.Left, ZIndex = 52, LayoutOrder = 1,
        }, inner)
        make("TextLabel", {
            BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
            Text = tostring(opts.Description or opts.Content or ""), TextColor3 = Theme.SubText, Font = BODY_FONT,
            TextSize = 11, TextWrapped = true, TextXAlignment = Enum.TextXAlignment.Left, ZIndex = 52, LayoutOrder = 2,
        }, inner)
        task.delay(tonumber(opts.Duration) or 4, function()
            if toast and toast.Parent then
                tween(toast, 0.25, { BackgroundTransparency = 1 })
                task.wait(0.25)
                pcall(function() toast:Destroy() end)
            end
        end)
    end

    -- ============================================================
    -- GROUPBOX ELEMENTS
    -- ============================================================
    local function newGroupbox(page, name)
        local box = make("Frame", {
            Size = UDim2.new(1, -6, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
            BackgroundColor3 = Theme.Black, BackgroundTransparency = 0.25, BorderSizePixel = 0,
        }, page)
        corner(box, UDim.new(0, 10)); stroke(box, 1.25, 0.1)
        pad(box, 8, 8, 8, 8)
        list(box, 6)
        make("TextLabel", {
            BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 20), Text = tostring(name or ""),
            TextColor3 = Theme.White, Font = FANCY_FONT, TextSize = 18, TextXAlignment = Enum.TextXAlignment.Left, LayoutOrder = 0,
        }, box)
        make("Frame", { Size = UDim2.new(1, 0, 0, 1), BackgroundColor3 = Theme.White, BackgroundTransparency = 0.4, BorderSizePixel = 0, LayoutOrder = 1 }, box)

        local order = 2
        local function nextOrder() order = order + 1; return order end
        local group = {}

        local function row(minHeight)
            local r = make("Frame", {
                Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
                BackgroundColor3 = Theme.DarkGray, BorderSizePixel = 0, LayoutOrder = nextOrder(),
            }, box)
            corner(r, UDim.new(0, 8)); stroke(r, 1, 0.55)
            make("UISizeConstraint", { MinSize = Vector2.new(0, minHeight or 30) }, r)
            return r
        end

        -- LABEL --------------------------------------------------
        function group:AddLabel(text)
            local lbl = make("TextLabel", {
                BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
                Text = tostring(text or ""), TextColor3 = Theme.SubText, Font = BODY_FONT, TextSize = 11,
                TextWrapped = true, TextXAlignment = Enum.TextXAlignment.Left, LayoutOrder = nextOrder(),
            }, box)
            local obj = {}
            function obj:SetText(t) lbl.Text = tostring(t) end
            function obj:Set(t) lbl.Text = tostring(t) end
            function obj:Destroy() lbl:Destroy() end
            return obj
        end

        -- TOGGLE -------------------------------------------------
        function group:AddToggle(a, b)
            local idx, opts = splitArgs(a, b)
            local key = idx and ("toggle:" .. tostring(idx)) or nil
            local r = row(32)
            pad(r, 7, 7, 10, 8)
            local text = make("TextLabel", {
                BackgroundTransparency = 1, Size = UDim2.new(1, -46, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
                Text = tostring(opts.Text or ""), TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 11,
                TextWrapped = true, TextXAlignment = Enum.TextXAlignment.Left,
            }, r)
            local track_ = make("Frame", {
                AnchorPoint = Vector2.new(1, 0.5), Position = UDim2.new(1, 0, 0.5, 0), Size = UDim2.fromOffset(36, 18),
                BackgroundColor3 = Theme.MidGray, BorderSizePixel = 0,
            }, r)
            corner(track_, UDim.new(1, 0)); stroke(track_, 1, 0.2)
            local knob = make("Frame", {
                AnchorPoint = Vector2.new(0, 0.5), Position = UDim2.new(0, 3, 0.5, 0), Size = UDim2.fromOffset(12, 12),
                BackgroundColor3 = Theme.White, BorderSizePixel = 0,
            }, track_)
            corner(knob, UDim.new(1, 0))
            local hit = make("TextButton", { BackgroundTransparency = 1, Size = UDim2.new(1, 0, 1, 0), Text = "", ZIndex = 5 }, r)

            local obj = { Value = opts.Default == true }
            local r0 = restored(key)
            if r0 ~= nil then obj.Value = (r0 == true) end
            local changed = {}
            local function render(animate)
                local on = obj.Value
                local props1 = { BackgroundColor3 = on and Theme.White or Theme.MidGray }
                local props2 = {
                    Position = on and UDim2.new(1, -15, 0.5, 0) or UDim2.new(0, 3, 0.5, 0),
                    BackgroundColor3 = on and Theme.Black or Theme.White,
                }
                if animate then tween(track_, 0.15, props1); tween(knob, 0.15, props2)
                else for k, v in pairs(props1) do track_[k] = v end; for k, v in pairs(props2) do knob[k] = v end end
            end
            function obj:SetValue(v, silent)
                v = v and true or false
                if obj.Value == v then return end
                obj.Value = v; render(true)
                if not silent then
                    persist(key, v)
                    safe(opts.Callback, v)
                    for _, fn in ipairs(changed) do safe(fn, v) end
                end
            end
            function obj:Set(v) obj:SetValue(v) end
            function obj:SetText(t) text.Text = tostring(t) end
            function obj:OnChanged(fn) changed[#changed + 1] = fn end
            track(hit.MouseButton1Click:Connect(function() obj:SetValue(not obj.Value) end))
            render(false)
            if obj.Value then safe(opts.Callback, true) end
            return obj
        end

        -- BUTTON -------------------------------------------------
        function group:AddButton(a, b)
            local text, opts = a, b
            if type(a) == "table" then opts = a; text = a.Text end
            opts = opts or {}
            local btn = make("TextButton", {
                Size = UDim2.new(1, 0, 0, 30), BackgroundColor3 = Theme.MidGray, BorderSizePixel = 0,
                Text = tostring(text or opts.Text or "Button"), TextColor3 = Theme.White, Font = BODY_FONT,
                TextSize = 11, TextWrapped = true, AutoButtonColor = false, LayoutOrder = nextOrder(),
            }, box)
            corner(btn, UDim.new(1, 0)); stroke(btn, 1, 0.2)
            track(btn.MouseEnter:Connect(function() tween(btn, 0.12, { BackgroundColor3 = Theme.BorderGray }) end))
            track(btn.MouseLeave:Connect(function() tween(btn, 0.12, { BackgroundColor3 = Theme.MidGray }) end))
            track(btn.MouseButton1Click:Connect(function()
                tween(btn, 0.08, { BackgroundColor3 = Theme.White })
                task.delay(0.1, function() tween(btn, 0.15, { BackgroundColor3 = Theme.MidGray }) end)
                safe(opts.Func or opts.Callback or opts.Function)
            end))
            local obj = {}
            function obj:SetText(t) btn.Text = tostring(t) end
            return obj
        end

        -- DROPDOWN -----------------------------------------------
        function group:AddDropdown(a, b)
            local idx, opts = splitArgs(a, b)
            local key = idx and ("dropdown:" .. tostring(idx)) or nil
            local values = opts.Values or {}
            local multi = opts.Multi == true
            local title = tostring(opts.Text or "Select")
            local obj = { Value = nil, Values = values }
            local selected = {}
            local current = nil
            if multi then
                if type(opts.Default) == "table" then
                    for k, v in pairs(opts.Default) do
                        if type(k) == "number" and type(v) == "string" then selected[v] = true
                        elseif v then selected[k] = true end
                    end
                end
                local r0 = restored(key)
                if type(r0) == "table" then
                    selected = {}
                    for k, v in pairs(r0) do
                        if type(k) == "string" and v then selected[k] = true
                        elseif type(k) == "number" and type(v) == "string" then selected[v] = true end
                    end
                end
                obj.Value = selected
            else
                current = opts.Default
                local r0 = restored(key)
                if type(r0) == "string" or type(r0) == "number" then current = r0 end
                obj.Value = current
            end

            local wrap = make("Frame", {
                Size = UDim2.new(1, 0, 0, 0), AutomaticSize = Enum.AutomaticSize.Y,
                BackgroundColor3 = Theme.DarkGray, BorderSizePixel = 0, LayoutOrder = nextOrder(),
            }, box)
            corner(wrap, UDim.new(0, 8)); stroke(wrap, 1, 0.55)
            local wrapLayout = list(wrap, 0)
            wrapLayout.HorizontalAlignment = Enum.HorizontalAlignment.Center
            local head = make("TextButton", {
                Size = UDim2.new(1, 0, 0, 30), BackgroundTransparency = 1, Text = "", LayoutOrder = 0,
            }, wrap)
            local headText = make("TextLabel", {
                BackgroundTransparency = 1, Position = UDim2.new(0, 10, 0, 0), Size = UDim2.new(1, -34, 1, 0),
                Text = "", TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 11,
                TextXAlignment = Enum.TextXAlignment.Left, TextTruncate = Enum.TextTruncate.AtEnd,
            }, head)
            local arrow = make("TextLabel", {
                BackgroundTransparency = 1, AnchorPoint = Vector2.new(1, 0.5), Position = UDim2.new(1, -8, 0.5, 0),
                Size = UDim2.fromOffset(16, 16), Text = "v", TextColor3 = Theme.SubText, Font = BODY_FONT, TextSize = 11,
            }, head)
            local listFrame = make("ScrollingFrame", {
                Size = UDim2.new(1, -12, 0, 0), BackgroundTransparency = 1, BorderSizePixel = 0,
                ScrollBarThickness = 3, ScrollBarImageColor3 = Theme.BorderGray, CanvasSize = UDim2.new(0, 0, 0, 0),
                AutomaticCanvasSize = Enum.AutomaticSize.Y, Visible = false, LayoutOrder = 1,
            }, wrap)
            list(listFrame, 3)

            local buttons = {}
            local function display()
                local shown
                if multi then
                    local names = {}
                    for _, v in ipairs(obj.Values) do if selected[v] then names[#names + 1] = tostring(v) end end
                    shown = #names > 0 and table.concat(names, ", ") or "None"
                else
                    shown = current ~= nil and tostring(current) or "None"
                end
                headText.Text = title .. ": " .. shown
            end
            local function paintButtons()
                for value, bt in pairs(buttons) do
                    local on = multi and selected[value] or (not multi and current == value)
                    bt.BackgroundColor3 = on and Theme.White or Theme.MidGray
                    bt.TextColor3 = on and Theme.Black or Theme.White
                end
            end
            local function fire(save)
                if save then persist(key, multi and selected or current) end
                if multi then safe(opts.Callback, selected) else safe(opts.Callback, current) end
            end
            local function close()
                listFrame.Visible = false; arrow.Text = "v"
            end
            local function rebuild()
                for _, c in ipairs(listFrame:GetChildren()) do
                    if c:IsA("TextButton") then c:Destroy() end
                end
                buttons = {}
                for i, value in ipairs(obj.Values) do
                    local bt = make("TextButton", {
                        Size = UDim2.new(1, -4, 0, 24), BackgroundColor3 = Theme.MidGray, BorderSizePixel = 0,
                        Text = tostring(value), TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 10.5,
                        AutoButtonColor = false, LayoutOrder = i,
                    }, listFrame)
                    corner(bt, UDim.new(0, 6))
                    buttons[value] = bt
                    track(bt.MouseButton1Click:Connect(function()
                        if multi then
                            selected[value] = (not selected[value]) or nil
                        else
                            current = value; obj.Value = value; close()
                        end
                        paintButtons(); display(); fire(true)
                    end))
                end
                local rows = math.min(#obj.Values, 6)
                listFrame.Size = UDim2.new(1, -12, 0, math.max(rows * 27, 0))
                paintButtons(); display()
            end
            track(head.MouseButton1Click:Connect(function()
                local opening = not listFrame.Visible
                listFrame.Visible = opening
                arrow.Text = opening and "^" or "v"
            end))
            function obj:SetValues(vals) obj.Values = vals or {}; rebuild() end
            function obj:SetValue(v)
                if multi then
                    selected = {}
                    if type(v) == "table" then for k, val in pairs(v) do if type(k) == "number" then selected[val] = true elseif val then selected[k] = true end end end
                    obj.Value = selected
                else
                    current = v; obj.Value = v
                end
                paintButtons(); display(); fire(true)
            end
            function obj:Set(v) obj:SetValue(v) end
            function obj:SetText(t) title = tostring(t); display() end
            rebuild()
            if (multi and next(selected) ~= nil) or (not multi and current ~= nil) then fire(false) end
            return obj
        end

        -- SLIDER -------------------------------------------------
        function group:AddSlider(a, b)
            local idx, opts = splitArgs(a, b)
            local key = "slider:" .. tostring(idx or opts.Text or "")
            local minV, maxV = tonumber(opts.Min) or 0, tonumber(opts.Max) or 100
            local rounding = tonumber(opts.Rounding) or 0
            local obj = { Value = math.clamp(tonumber(opts.Default) or minV, minV, maxV) }
            local mult = 10 ^ rounding
            local function snap(v) return math.floor(v * mult + 0.5) / mult end
            local r0 = restored(key)
            if type(r0) == "number" then obj.Value = snap(math.clamp(r0, minV, maxV)) end

            local r = row(46)
            pad(r, 6, 8, 10, 10)
            local title = make("TextLabel", {
                BackgroundTransparency = 1, Size = UDim2.new(1, -50, 0, 16), Text = tostring(opts.Text or ""),
                TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 11, TextXAlignment = Enum.TextXAlignment.Left,
                TextTruncate = Enum.TextTruncate.AtEnd,
            }, r)
            local valLbl = make("TextLabel", {
                BackgroundTransparency = 1, AnchorPoint = Vector2.new(1, 0), Position = UDim2.new(1, 0, 0, 0),
                Size = UDim2.fromOffset(48, 16), Text = "", TextColor3 = Theme.SubText, Font = BODY_FONT, TextSize = 11,
                TextXAlignment = Enum.TextXAlignment.Right,
            }, r)
            local bar = make("Frame", {
                Position = UDim2.new(0, 0, 0, 26), Size = UDim2.new(1, 0, 0, 6), BackgroundColor3 = Theme.MidGray, BorderSizePixel = 0,
            }, r)
            corner(bar, UDim.new(1, 0)); stroke(bar, 1, 0.5)
            local fill = make("Frame", { Size = UDim2.new(0, 0, 1, 0), BackgroundColor3 = Theme.White, BorderSizePixel = 0 }, bar)
            corner(fill, UDim.new(1, 0))
            local knob = make("Frame", {
                AnchorPoint = Vector2.new(0.5, 0.5), Position = UDim2.new(0, 0, 0.5, 0), Size = UDim2.fromOffset(14, 14),
                BackgroundColor3 = Theme.White, BorderSizePixel = 0,
            }, bar)
            corner(knob, UDim.new(1, 0)); stroke(knob, 1, 0.2)
            local hit = make("TextButton", {
                Position = UDim2.new(0, 0, 0, 18), Size = UDim2.new(1, 0, 0, 22), BackgroundTransparency = 1, Text = "", ZIndex = 5,
            }, r)

            local function render()
                local alpha = (maxV == minV) and 0 or (obj.Value - minV) / (maxV - minV)
                fill.Size = UDim2.new(alpha, 0, 1, 0)
                knob.Position = UDim2.new(alpha, 0, 0.5, 0)
                valLbl.Text = tostring(obj.Value)
            end
            function obj:SetValue(v, silent)
                obj.Value = snap(math.clamp(tonumber(v) or minV, minV, maxV))
                render()
                if not silent then persist(key, obj.Value); safe(opts.Callback, obj.Value) end
            end
            function obj:Set(v) obj:SetValue(v) end
            function obj:SetText(t) title.Text = tostring(t) end

            local dragging = false
            local function update(x)
                local alpha = math.clamp((x - bar.AbsolutePosition.X) / math.max(bar.AbsoluteSize.X, 1), 0, 1)
                local v = snap(minV + (maxV - minV) * alpha)
                if v ~= obj.Value then
                    obj.Value = v; render(); persist(key, v); safe(opts.Callback, v)
                end
            end
            track(hit.InputBegan:Connect(function(input)
                if input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch then
                    dragging = true
                    setScroll(false)
                    update(input.Position.X)
                end
            end))
            track(UserInputService.InputChanged:Connect(function(input)
                if dragging and (input.UserInputType == Enum.UserInputType.MouseMovement or input.UserInputType == Enum.UserInputType.Touch) then
                    update(input.Position.X)
                end
            end))
            track(UserInputService.InputEnded:Connect(function(input)
                if dragging and (input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch) then
                    dragging = false
                    setScroll(true)
                end
            end))
            render()
            safe(opts.Callback, obj.Value)
            return obj
        end

        -- INPUT --------------------------------------------------
        function group:AddInput(a, b)
            local idx, opts = splitArgs(a, b)
            local key = idx and ("input:" .. tostring(idx)) or nil
            local r = row(52)
            pad(r, 6, 8, 10, 10)
            make("TextLabel", {
                BackgroundTransparency = 1, Size = UDim2.new(1, 0, 0, 16), Text = tostring(opts.Text or ""),
                TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 11, TextXAlignment = Enum.TextXAlignment.Left,
            }, r)
            local boxInput = make("TextBox", {
                Position = UDim2.new(0, 0, 0, 20), Size = UDim2.new(1, 0, 0, 24), BackgroundColor3 = Theme.Black,
                BorderSizePixel = 0, Text = tostring(opts.Default or ""), PlaceholderText = tostring(opts.Placeholder or ""),
                PlaceholderColor3 = Theme.SubText, TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 11,
                ClearTextOnFocus = false, TextXAlignment = Enum.TextXAlignment.Left,
            }, r)
            corner(boxInput, UDim.new(1, 0)); stroke(boxInput, 1, 0.4); pad(boxInput, 0, 0, 10, 10)
            local r0 = restored(key)
            if type(r0) == "string" then boxInput.Text = r0 end
            local obj = { Value = boxInput.Text }
            function obj:SetValue(v) boxInput.Text = tostring(v or ""); obj.Value = boxInput.Text end
            function obj:Set(v) obj:SetValue(v) end
            track(boxInput.FocusLost:Connect(function()
                obj.Value = boxInput.Text
                persist(key, boxInput.Text)
                safe(opts.Callback, boxInput.Text)
            end))
            if boxInput.Text ~= "" then safe(opts.Callback, boxInput.Text) end
            return obj
        end

        return group
    end

    -- ============================================================
    -- WINDOW
    -- ============================================================
    function lib:CreateWindow(opts)
        opts = opts or {}
        local cam = workspace.CurrentCamera
        local vp = cam and cam.ViewportSize or Vector2.new(800, 600)
        local W = math.clamp(vp.X - 24, 300, 560)
        local H = math.clamp(vp.Y - 70, 240, 360)
        local TITLE_H = 40

        Main = make("Frame", {
            Name = "Main", Size = UDim2.fromOffset(W, H), Position = UDim2.fromOffset(16, 48),
            BackgroundColor3 = Theme.Black, BackgroundTransparency = 0.06, BorderSizePixel = 0, Active = true,
        }, ScreenGui)
        corner(Main, UDim.new(0, 12)); stroke(Main, 1.5, 0)

        local Title = make("TextLabel", {
            Size = UDim2.new(1, -80, 0, TITLE_H), Position = UDim2.new(0, 12, 0, 0), BackgroundTransparency = 1,
            Text = tostring(opts.Title or "Brineland"), TextColor3 = Theme.White, Font = FANCY_FONT, TextSize = 22,
            TextXAlignment = Enum.TextXAlignment.Left,
        }, Main)
        -- keep the title compact: put the subtitle after the title text instead of a second row
        if opts.Subtitle and opts.Subtitle ~= "" then
            Title.Text = tostring(opts.Title or "Brineland") .. "  -  " .. tostring(opts.Subtitle)
            Title.TextSize = 18
        end
        makeDraggable(Main, Title)

        local function headBtn(txt, xOff)
            local b = make("TextButton", {
                AnchorPoint = Vector2.new(1, 0.5), Position = UDim2.new(1, xOff, 0, TITLE_H / 2),
                Size = UDim2.fromOffset(28, 24), BackgroundColor3 = Theme.DarkGray, BorderSizePixel = 0,
                Text = txt, TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 12, AutoButtonColor = false,
            }, Main)
            corner(b, UDim.new(1, 0)); stroke(b, 1, 0.2)
            return b
        end
        local MinBtn = headBtn("-", -44)
        local CloseBtn = headBtn("X", -10)

        make("Frame", {
            Size = UDim2.new(1, -16, 0, 1), Position = UDim2.new(0, 8, 0, TITLE_H), BackgroundColor3 = Theme.White,
            BackgroundTransparency = 0.2, BorderSizePixel = 0,
        }, Main)

        Body = make("Frame", {
            Position = UDim2.new(0, 0, 0, TITLE_H + 2), Size = UDim2.new(1, 0, 1, -(TITLE_H + 2)),
            BackgroundTransparency = 1, ClipsDescendants = true,
        }, Main)

        TabList = make("ScrollingFrame", {
            Position = UDim2.new(0, 8, 0, 6), Size = UDim2.new(0, 108, 1, -14), BackgroundTransparency = 1, BorderSizePixel = 0,
            ScrollBarThickness = 2, ScrollBarImageColor3 = Theme.BorderGray, CanvasSize = UDim2.new(0, 0, 0, 0),
            AutomaticCanvasSize = Enum.AutomaticSize.Y,
        }, Body)
        list(TabList, 5)
        pad(TabList, 0, 4, 0, 4)

        make("Frame", {
            Position = UDim2.new(0, 122, 0, 6), Size = UDim2.new(0, 1, 1, -14), BackgroundColor3 = Theme.White,
            BackgroundTransparency = 0.6, BorderSizePixel = 0,
        }, Body)

        Pages = make("Frame", {
            Position = UDim2.new(0, 128, 0, 6), Size = UDim2.new(1, -136, 1, -14), BackgroundTransparency = 1,
        }, Body)

        -- minimise / close
        local minimised = false
        track(MinBtn.MouseButton1Click:Connect(function()
            minimised = not minimised
            Body.Visible = not minimised
            Main.Size = minimised and UDim2.fromOffset(W, TITLE_H + 2) or UDim2.fromOffset(W, H)
            MinBtn.Text = minimised and "+" or "-"
        end))
        track(CloseBtn.MouseButton1Click:Connect(function()
            alive = false
            for _, fn in ipairs(closeHooks) do pcall(fn) end
            flush()
            for _, c in ipairs(connections) do pcall(function() c:Disconnect() end) end
            pcall(function() ScreenGui:Destroy() end)
        end))
        track(UserInputService.InputBegan:Connect(function(input, gp)
            if not gp and input.KeyCode == Enum.KeyCode.RightShift and Main and Main.Parent then
                Main.Visible = not Main.Visible
            end
        end))

        local tabs, firstTab = {}, nil
        window.Tabs = tabs

        local function selectTab(tab)
            for _, t in ipairs(tabs) do
                local on = (t == tab)
                t.Page.Visible = on
                t.Button.BackgroundColor3 = on and Theme.White or Theme.DarkGray
                t.Button.TextColor3 = on and Theme.Black or Theme.White
            end
            activePage = tab.Page
        end

        function window:AddTab(name)
            local btn = make("TextButton", {
                Size = UDim2.new(1, -4, 0, 30), BackgroundColor3 = Theme.DarkGray, BorderSizePixel = 0,
                Text = tostring(name), TextColor3 = Theme.White, Font = BODY_FONT, TextSize = 10.5,
                TextWrapped = true, AutoButtonColor = false, LayoutOrder = #tabs + 1,
            }, TabList)
            corner(btn, UDim.new(1, 0)); stroke(btn, 1, 0.3)
            local page = make("ScrollingFrame", {
                Size = UDim2.new(1, 0, 1, 0), BackgroundTransparency = 1, BorderSizePixel = 0, Visible = false,
                ScrollBarThickness = 3, ScrollBarImageColor3 = Theme.BorderGray, CanvasSize = UDim2.new(0, 0, 0, 0),
                AutomaticCanvasSize = Enum.AutomaticSize.Y,
            }, Pages)
            list(page, 8)
            pad(page, 0, 8, 0, 0)

            local tab = { Button = btn, Page = page, Name = name }
            tabs[#tabs + 1] = tab
            function tab:AddLeftGroupbox(n) return newGroupbox(page, n) end
            function tab:AddRightGroupbox(n) return newGroupbox(page, n) end
            function tab:AddGroupbox(n) return newGroupbox(page, n) end
            track(btn.MouseButton1Click:Connect(function() selectTab(tab) end))
            if not firstTab then firstTab = tab; selectTab(tab) end
            return tab
        end

        return window
    end

    -- ============================================================
    -- FLOATING OPEN/CLOSE BUTTON (lib.ToggleUI())
    -- ============================================================
    function lib.ToggleUI()
        if FloatBtn and FloatBtn.Parent then return end
        FloatBtn = make("TextButton", {
            Name = "BrinelandToggle", AnchorPoint = Vector2.new(1, 0), Position = UDim2.new(1, -12, 0, 12),
            Size = UDim2.fromOffset(40, 40), BackgroundColor3 = Theme.Black, BackgroundTransparency = 0.06,
            BorderSizePixel = 0, Text = "B", TextColor3 = Theme.White, Font = FANCY_FONT, TextSize = 22,
            AutoButtonColor = false, ZIndex = 20,
        }, ScreenGui)
        corner(FloatBtn, UDim.new(1, 0)); stroke(FloatBtn, 1.5, 0)
        makeDraggable(FloatBtn, FloatBtn)
        local downAt
        track(FloatBtn.InputBegan:Connect(function(input)
            if input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch then
                downAt = FloatBtn.AbsolutePosition
            end
        end))
        track(FloatBtn.InputEnded:Connect(function(input)
            if input.UserInputType == Enum.UserInputType.MouseButton1 or input.UserInputType == Enum.UserInputType.Touch then
                -- only toggle on a tap, not after dragging the button around
                if downAt and (FloatBtn.AbsolutePosition - downAt).Magnitude < 6 and Main and Main.Parent then
                    Main.Visible = not Main.Visible
                end
            end
        end))
    end

    return lib
end)()

-- ============================================================
-- SILENT AIM (NPC TARGETS ONLY)
-- Redirects the raycast / mouse position the game reads when YOU shoot, so shots go to the
-- nearest NPC in range without moving your camera. Real players are never targeted.
-- ============================================================
local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local LP = Players.LocalPlayer
local mouse = LP:GetMouse()

local cfg = { Enabled = false, Range = 300, Part = "Head", WallCheck = true, Highlight = true }
local hooksOk = type(hookmetamethod) == "function" and type(getnamecallmethod) == "function" and type(checkcaller) == "function"
local wrap = type(newcclosure) == "function" and newcclosure or function(f) return f end

-- ---------------- NPC registry (no full-map scan every frame) ----------------
local npcs = setmetatable({}, { __mode = "k" }) -- model -> humanoid
local function isNpcModel(model)
    return model ~= nil and model:IsA("Model") and model ~= LP.Character and Players:GetPlayerFromCharacter(model) == nil
end
local function register(humanoid)
    local model = humanoid.Parent
    if isNpcModel(model) then npcs[model] = humanoid end
end
task.spawn(function()
    local count = 0
    for _, inst in ipairs(workspace:GetDescendants()) do
        if inst:IsA("Humanoid") then register(inst) end
        count = count + 1
        if count % 1500 == 0 then task.wait() end
    end
end)
workspace.DescendantAdded:Connect(function(inst)
    if inst:IsA("Humanoid") then
        task.defer(register, inst) -- parent is set by the time this runs
    end
end)
workspace.DescendantRemoving:Connect(function(inst)
    if inst:IsA("Humanoid") then npcs[inst.Parent] = nil end
end)

-- ---------------- target selection ----------------
local targetModel, targetPart = nil, nil
local highlight

local function aimPartOf(model)
    return model:FindFirstChild(cfg.Part) or model:FindFirstChild("HumanoidRootPart") or model:FindFirstChild("Torso")
end

local function visibleFromCamera(part, model)
    local camera = workspace.CurrentCamera
    if not camera then return true end
    local params = RaycastParams.new()
    params.FilterType = Enum.RaycastFilterType.Exclude
    params.FilterDescendantsInstances = { LP.Character, model }
    local origin = camera.CFrame.Position
    return workspace:Raycast(origin, part.Position - origin, params) == nil
end

local function pickTarget()
    local character = LP.Character
    local root = character and character:FindFirstChild("HumanoidRootPart")
    if not root then return nil, nil end
    local bestModel, bestPart, bestDistance = nil, nil, cfg.Range
    for model, humanoid in pairs(npcs) do
        if model.Parent and humanoid.Parent == model and humanoid.Health > 0 and Players:GetPlayerFromCharacter(model) == nil then
            local part = aimPartOf(model)
            if part then
                local distance = (part.Position - root.Position).Magnitude
                if distance < bestDistance and (not cfg.WallCheck or visibleFromCamera(part, model)) then
                    bestModel, bestPart, bestDistance = model, part, distance
                end
            end
        end
    end
    return bestModel, bestPart
end

local statusLabel
local running = true
task.spawn(function()
    while running do
        task.wait(0.1)
        if cfg.Enabled then
            local ok, model, part = pcall(pickTarget)
            if ok then targetModel, targetPart = model, part else targetModel, targetPart = nil, nil end
        else
            targetModel, targetPart = nil, nil
        end
        if highlight then
            highlight.Adornee = (cfg.Enabled and cfg.Highlight) and targetModel or nil
        end
        if statusLabel then pcall(function()
            local character = LP.Character
            local root = character and character:FindFirstChild("HumanoidRootPart")
            if targetModel and targetPart and root then
                statusLabel:SetText(string.format("Target: %s (%d studs)", tostring(targetModel.Name), math.floor((targetPart.Position - root.Position).Magnitude)))
            else
                statusLabel:SetText(cfg.Enabled and "Target: none in range" or "Silent aim is off")
            end
        end) end
    end
end)

-- ---------------- the redirect ----------------
local function redirect(origin, direction)
    local toTarget = targetPart.Position - origin
    local length = math.max(direction.Magnitude, toTarget.Magnitude + 5)
    return toTarget.Unit * length
end

if hooksOk then
    local installed, err = pcall(function()
        local oldNamecall
        oldNamecall = hookmetamethod(game, "__namecall", wrap(function(self, ...)
            if cfg.Enabled and targetPart and self == workspace and not checkcaller() then
                local method = getnamecallmethod()
                if method == "Raycast" then
                    local origin, direction, params = ...
                    if typeof(origin) == "Vector3" and typeof(direction) == "Vector3" then
                        return oldNamecall(self, origin, redirect(origin, direction), params)
                    end
                elseif method == "FindPartOnRay" or method == "FindPartOnRayWithIgnoreList" or method == "FindPartOnRayWithWhitelist" then
                    local ray, a, b, c = ...
                    if typeof(ray) == "Ray" then
                        return oldNamecall(self, Ray.new(ray.Origin, redirect(ray.Origin, ray.Direction)), a, b, c)
                    end
                end
            end
            return oldNamecall(self, ...)
        end))

        local oldIndex
        oldIndex = hookmetamethod(game, "__index", wrap(function(self, key)
            if cfg.Enabled and targetPart and self == mouse and not checkcaller() then
                if key == "Hit" then return CFrame.new(targetPart.Position) end
                if key == "Target" then return targetPart end
            end
            return oldIndex(self, key)
        end))
    end)
    if not installed then
        hooksOk = false
        warn("[BRINELAND SILENT AIM] Could not install hooks: " .. tostring(err))
    end
end

-- ---------------- Brineland GUI ----------------
highlight = Instance.new("Highlight")
highlight.FillTransparency = 1
highlight.OutlineColor = Color3.fromRGB(255, 255, 255)
highlight.OutlineTransparency = 0
highlight.Parent = LP:WaitForChild("PlayerGui")

local window = lib:CreateWindow({ Title = "Brineland", Subtitle = "Silent Aim" })
local tab = window:AddTab("Silent Aim")
local box = tab:AddLeftGroupbox("NPC Silent Aim")

box:AddLabel(hooksOk
    and "Targets the nearest NPC in range. Real players are never targeted."
    or "This executor does not support the hooks silent aim needs (hookmetamethod / getnamecallmethod / checkcaller).")

box:AddToggle("SA_Enabled", {
    Text = "Silent Aim (NPCs)",
    Default = false,
    Callback = function(value)
        if value and not hooksOk then
            lib:Notify({ Title = "Silent Aim", Description = "Executor does not support the required hooks.", Duration = 5 })
            return
        end
        cfg.Enabled = value
    end,
})
box:AddSlider("SA_Range", {
    Text = "Max Range (studs)",
    Min = 50, Max = 1500, Default = 300, Rounding = 0,
    Callback = function(value) cfg.Range = value end,
})
box:AddDropdown("SA_Part", {
    Text = "Aim Part",
    Values = { "Head", "HumanoidRootPart", "UpperTorso", "Torso" },
    Default = "Head",
    Callback = function(value) cfg.Part = value end,
})
box:AddToggle("SA_WallCheck", {
    Text = "Wall Check (only visible NPCs)",
    Default = true,
    Callback = function(value) cfg.WallCheck = value end,
})
box:AddToggle("SA_Highlight", {
    Text = "Highlight Target",
    Default = true,
    Callback = function(value) cfg.Highlight = value end,
})
statusLabel = box:AddLabel("Silent aim is off")

lib.OnClose(function()
    running = false
    cfg.Enabled = false
    if highlight then highlight.Adornee = nil; highlight:Destroy() end
end)
lib.ToggleUI()
lib:Notify({ Title = "Brineland", Description = "Silent Aim loaded (NPC targets only).", Duration = 4 })
