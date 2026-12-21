"""Draws the 64x32 equipped-armor texture for an armour set: a solid base colour per body part,
shaded by a simple directional light (top brighter, sides and back darker, like skinsmith's LIGHT
table), with a trim colour as a band. One texture draws the whole body (helmet on the head, the
chestplate on body+arms, leggings and boots on the legs); the same PNG is shipped for both the
"humanoid" and the "humanoid_leggings" layers (the simplest of the two options the equipment-asset
schema allows, see docs/decisions/itens-do-mod.md).
"""
from . import layout
from .sheet import Sheet, shade

LIGHT = {"top": 18, "front": 0, "right": -10, "left": -10, "back": -18, "bottom": -22}


def _lit(face):
    return LIGHT[face]


def garment(cloth, trim, hood=True, boots=True):
    """A light 4-piece set's full-body texture: cloth on the robe/cloak and legs, a hood on the
    head (or a bare head if hood=False, for a set whose helmet piece is not drawn here), a trim band
    at the hem of the body and the cuffs of the legs, and darker boots at the foot of the legs."""
    sheet = Sheet()
    head_color = cloth if hood else shade(cloth, 40)  # bare skin tone if no hood drawn
    sheet.paint("head", lambda *a: head_color, shade_by=_lit)
    sheet.paint("body", lambda *a: cloth, shade_by=_lit)
    sheet.paint("arm", lambda *a: cloth, shade_by=_lit)

    def leg_color(face, u, v, w, h):
        if boots and v >= h - 3:
            return shade(trim, -30)  # boots at the ankle
        return cloth

    sheet.paint("leg", leg_color, shade_by=_lit)
    # A trim band: the hem of the robe (bottom row of the body) and the shoulders (top row of the arm).
    for face in ("front", "right", "left", "back"):
        _, _, w, h = layout.faces("body")[face]
        for u in range(w):
            sheet.set("body", face, u, h - 1, shade(trim, _lit(face)))
        _, _, w, h = layout.faces("arm")[face]
        for u in range(w):
            sheet.set("arm", face, u, 0, shade(trim, _lit(face)))
    return sheet.img
