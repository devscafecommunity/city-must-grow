package com.devscafe.citymustgrow.client.actor;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * The actor's body: vanilla geometry, baked from the zombie villager's layers (a humanoid with a
 * villager's head, nose, robe and free arms), animated like any humanoid mob: walking, swinging a
 * weapon, raising a shield or a bow. Unlike the zombie villager it never holds its arms out.
 */
public final class ActorModel extends HumanoidModel<ActorRenderState> {

    public ActorModel(ModelPart root) {
        super(root);
    }
}
