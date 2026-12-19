package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.protocol.ActorView;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/**
 * Draws an actor ({@code citymustgrow:actor}) with vanilla parts only: the player's baked model and
 * armor layers, vanilla held-item, head-item and armor layers, in the skin of its outfit and look
 * ({@link PeopleSkins}). Equipment, scale and name come through vanilla sync; the outfit through
 * {@link ActorView}.
 *
 * <p>Generic over the entity class so this module never sees the server-side {@code Actor}: the
 * loaders instantiate it with that class.
 */
public final class ActorRenderer<T extends Mob & ActorView> extends HumanoidMobRenderer<T, ActorRenderState, ActorModel> {

    private static final float SHADOW = 0.5f;

    public ActorRenderer(EntityRendererProvider.Context context) {
        // The player's body (decision vida-social-e-gente-propria §4): no villager's nose nor big head.
        super(context, new ActorModel(context.bakeLayer(ModelLayers.PLAYER)),
                new ActorModel(context.bakeLayer(ModelLayers.PLAYER)), SHADOW);
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), ActorModel::new),
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), ActorModel::new),
                context.getEquipmentRenderer()));
    }

    @Override
    public Identifier getTextureLocation(ActorRenderState state) {
        return state.skin;
    }

    @Override
    public ActorRenderState createRenderState() {
        return new ActorRenderState();
    }

    @Override
    public void extractRenderState(T actor, ActorRenderState state, float partialTick) {
        super.extractRenderState(actor, state, partialTick);
        state.clothesColor = actor.clothesColor();
        state.skin = PeopleSkins.of(actor.outfit(), actor.getUUID(), actor.sex());
    }
}
