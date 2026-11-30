local WS = debug.getinfo(1, "S").source:match("^@?(.*)mods/HarvestSweep/") -- run with an absolute script path
dofile(WS .. ".claude/skills/pack-icon-animation/assets/pixel_art.lua")
local OUT = WS .. "mods/HarvestSweep/dev/icon/sprites/"
local key = PA.key

local function hash(x, y, s) return (x * 73 + y * 151 + s * 37 + x * y * 11) % 29 end

local D = { a = "#2E190E", b = "#47260F", c = "#643717", d = "#85501F", e = "#A76C2C", f = "#C58A3F" }
local order = { "a", "b", "c", "d", "e", "f" }
local function down(ch, n)
  for i, v in ipairs(order) do if v == ch then return order[math.max(1, i - n)] end end
end

local top, side = {}, {}
for y = 0, 15 do
  for x = 0, 15 do
    local band = ({ "e", "d", "c", "b" })[(y % 4) + 1]
    if band ~= "b" and hash(x, y, 1) < 4 then band = down(band, 1) end
    if band == "d" and hash(x, y, 5) < 3 then band = "e" end
    if y == 0 or x == 0 then band = "f" elseif y == 15 or x == 15 then band = "c" end
    top[key(x, y)] = D[band]
    local s = "d"
    if y < 3 then s = "c" end
    local h = hash(x // 2, y // 2, 3)
    if h < 5 then s = down(s, 1) elseif h > 25 then s = "e" end
    if y == 0 then s = "e" elseif x == 0 then s = "e" elseif y == 15 or x == 15 then s = "b" end
    side[key(x, y)] = s
  end
end
PA.save_pixels(OUT .. "farm_top", 16, 16, top)
for name, n in pairs({ farm_left = 1, farm_right = 2 }) do
  local px = {}
  for k, ch in pairs(side) do px[k] = D[down(ch, n)] end
  PA.save_pixels(OUT .. name, 16, 16, px)
end

local W = { G = "#6E430C", H = "#A8720F", I = "#D89B1B", J = "#F4C22E", K = "#FFDF5C", L = "#FFF3AE",
            o = "#4F5A12", p = "#7E8419", s = "#B3A526" }
local function wheat(name, dim)
  local px = {}
  local function put(x, y, c)
    if x >= 0 and x < 16 and y >= 0 and y < 16 then
      if dim then c = ({ L = "K", K = "J", J = "I", I = "H", H = "G", G = "G", s = "p", p = "o", o = "o" })[c] end
      px[key(x, y)] = W[c]
    end
  end
  for _, st in ipairs({ { 0, 9 }, { 4, 8 }, { 8, 10 }, { 15, 7 } }) do
    for y = st[2], 15 do put(st[1], y, y < 12 and "p" or "o") end
    put(st[1], st[2], "J"); put(st[1], st[2] + 1, "I")
  end
  for _, h in ipairs({ { 2, 2 }, { 6, 0 }, { 10, 3 }, { 13, 1 } }) do
    local cx, t = h[1], h[2]
    for y = t + 8, 15 do put(cx, y, y < 12 and "s" or (y < 14 and "p" or "o")) end
    put(cx, t, "L")
    for i = 1, 7 do
      local y = t + i
      local odd = i % 2 == 1
      put(cx, y, i < 3 and "K" or (i < 6 and "J" or "I"))
      put(cx - 1, y, odd and "L" or "I")
      put(cx + 1, y, odd and "H" or "J")
    end
    put(cx - 1, t + 7, "H"); put(cx + 1, t + 7, "G")
    put(cx + 1, 13, "s"); put(cx - 1, 12, "p")
  end
  PA.save_pixels(OUT .. name, 16, 16, px)
end
wheat("wheat", false)
wheat("wheat_dim", true)

PA.sprite_from_grid(OUT .. "seedling", {
  "................", "................", "................", "................",
  "................", "................", "................", "................",
  "................", "................",
  "..a.......a.....", "..ab..a...ab..a.", ".cb..abc.cb..ab.", "..bc.cb...bc.cb.",
  "..cd..c...cd..c.", "..d...d...d...d.",
}, { a = "#C8F46A", b = "#82D13C", c = "#4FA02A", d = "#2F6B1E" })

-- the hoe (director's pick "A", 2026-11-30): our own pixels on the vanilla diamond hoe's layout; hoe.py swings it
PA.sprite_from_grid(OUT .. "hoe_item", {
  "................",
  ".......ooo......",
  "......ohllo.....",
  ".......kkmlokQ..",
  ".........kmmWK..",
  "..........Qlmk..",
  ".........QwKk...",
  "........QWK.....",
  ".......QwK......",
  "......QWK.......",
  ".....QwK........",
  "....QWK.........",
  "...QwK..........",
  "..QWK...........",
  "..KK............",
  "................",
}, { k = "#0A2B28", o = "#12493F", m = "#2CCBB0", l = "#52EFD3", h = "#B4FFF0",
     K = "#2A1F0C", Q = "#4C3817", w = "#6C5020", W = "#92702E" })

PA.sprite_from_grid(OUT .. "wheat_item", {
  "................",
  "..........GG....",
  ".....GG..GLKG...",
  "....GLKGGLKJHG..",
  "....GKJHLKJHG...",
  ".GG.GJLKKJHG....",
  "GLKGGLKJJHG.....",
  "GKJHLKJHHG......",
  ".GJLKJHsG.......",
  "..GKJHsG........",
  "...GGspGG.......",
  "...oHHHHIo......",
  "...spoGGso......",
  "..spo..spo......",
  ".spo...po.......",
  ".oo....o........",
}, W)

PA.sprite_from_grid(OUT .. "seed_item", {
  "................", "................", "................",
  ".........dd.....", "........dabd....", "........dbcd....",
  "...dd....dd.....", "..dabd..........", "..dbbcd....dd...", "...dcd....dabd..",
  "....d.....dbbcd.", "...........dcd..", "......dd....d...", ".....dabd.......",
  ".....dbcd.......", "......dd........",
}, { a = "#C8F46A", b = "#82D13C", c = "#4FA02A", d = "#1F4716" })

PA.sprite_from_grid(OUT .. "fx_spark", {
  "...ww...", "...ww...", "...yy...", "wwyWWyww", "wwyWWyww", "...yy...", "...ww...", "...ww...",
}, { w = "#FFFFFF", y = "#FFE14D", W = "#FFF7BD" })

PA.sprite_from_grid(OUT .. "chips", {
  "KKJ.sss.", "KJI.spo.", ".JHH.po.", "..H.....", "aab.LL..", "abc.LKJ.", ".bc..JI.", "......H.",
}, { L = "#FFF3AE", K = "#FFDF5C", J = "#F4C22E", I = "#D89B1B", H = "#A8720F", s = "#B3A526", p = "#7E8419", o = "#4F5A12",
     a = "#C8F46A", b = "#82D13C", c = "#4FA02A" })

local smear = {}
for x = 0, 31 do
  local u = x / 31
  local cy = 5 + math.floor(3.4 * u * u + 0.5)
  local th = math.max(1, math.floor(7 * (1 - u) ^ 0.8 + 0.5))
  for i = 0, th - 1 do
    local y = cy - th // 2 + i
    local c = (i == 0 or x < 3) and "#FFFFFF" or (i < th / 2 and "#E4FFF9" or "#9FF2E4")
    if not (x > 22 and (x + i) % 3 == 0) then smear[key(x, y)] = c end
  end
end
for x = 8, 20 do smear[key(x, 12)] = "#E4FFF9" end
for x = 6, 15 do smear[key(x, 1)] = "#FFFFFF" end
PA.save_pixels(OUT .. "fx_smear", 32, 16, smear)

local cream = { "#FFFFFF", "#FFF9E0", "#FFF9E0", "#FFF9E0", "#FFEFC0", "#FFEFC0", "#FFEFC0", "#F2D690", "#F2D690", "#F2D690" }
local gold = { "#FFF7BD", "#FFE14D", "#FFE14D", "#FFE14D", "#FBB829", "#FBB829", "#FBB829", "#E8891C", "#E8891C", "#E8891C" }
PA.title_sprite(OUT .. "title_harvest", "HARVEST", { bands = cream, extrude = { "#C79A52", "#7E5A2A" } })
PA.title_sprite(OUT .. "title_sweep", "SWEEP", { bands = gold, extrude = { "#B3561A", "#7A3510" } })
PA.label_sprite(OUT .. "tagline", "ONE SWING. REPLANTED.", function(i) return i > 11 and "#C8F46A" or "#FFFFFF" end)

local function plate(name, w, h, motifs, shadow)
  local px = {}
  for y = 0, h - 1 do for x = 0, w - 1 do px[key(x, y)] = "#37724F" end end
  if shadow then
    local cx, cy, rx, ry = shadow[1], shadow[2], shadow[3], shadow[4]
    for y = 0, h - 1 do for x = 0, w - 1 do
      if ((x + 0.5 - cx) / rx) ^ 2 + ((y + 0.5 - cy) / ry) ^ 2 <= 1 then px[key(x, y)] = "#28573D" end
    end end
  end
  for _, m in ipairs(motifs) do
    local x, y, big = m[1], m[2], m[3]
    local c = big and "#66A171" or "#4D8A60"
    px[key(x, y)] = c
    if big then px[key(x - 1, y)] = c; px[key(x + 1, y)] = c; px[key(x, y - 1)] = c; px[key(x, y + 1)] = c end
  end
  PA.save_pixels(OUT .. name, w, h, px)
end
plate("bg_icon", 64, 64, {}, { 32, 47, 24, 7 })
plate("bg_banner", 192, 64, { { 5, 8, true }, { 66, 5, false }, { 92, 55, true }, { 112, 9, false }, { 183, 7, true },
  { 178, 52, false }, { 12, 58, false }, { 104, 33, false } }, { 147, 48, 24, 6 })
