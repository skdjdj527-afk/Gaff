# Umbra Spear PvP - Fabric 1.21.11 (client mod)

Press G (rebindable in Controls): switches to the hotbar spear with the highest Lunge level,
hits (Lunge dash) and switches back to your original slot. Hold G to repeat.
Press H (or the Mod Menu config button) for four separate settings:

- Switch delay: ticks to wait before switching to the spear (0-100)
- Hit delay: ticks to wait after switching, before the hit (0-100)
- Switch-back delay: ticks to wait after the hit, before switching back (0-100)
- Attack bar charge: minimum attack-bar charge before the hit (0-100 %, 0 = off)

All at 0 = the whole cycle runs inside one tick. 1 tick = 0.05 s.
The spear must be in the hotbar. No empty slot is needed.
Requires Fabric API (Mod Menu optional). Works in singleplayer and on servers (client-side only).
Does nothing if: no Lunge spear in hotbar, hunger below 6, in water, or a screen is open.
