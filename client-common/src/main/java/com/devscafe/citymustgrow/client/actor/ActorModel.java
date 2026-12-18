package com.devscafe.citymustgrow.client.actor;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * The actor's body: vanilla geometry, baked from the player's layers (a player's head, body, arms and
 * legs with their outer layers), animated like any humanoid mob: walking, swinging a weapon, raising
 * a shield or a bow.
 */
public final class ActorModel extends HumanoidModel<ActorRenderState> {

    public ActorModel(ModelPart root) {
        super(root);
    }
}
