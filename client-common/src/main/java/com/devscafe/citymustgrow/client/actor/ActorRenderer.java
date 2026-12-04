package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.protocol.ActorView;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/**
 * Draws an actor ({@code citymustgrow:actor}) with vanilla parts only: the zombie villager's baked
 * model and armor layers, vanilla held-item, head-item and armor layers, plus the dyed clothes.
 * Equipment, scale and name come through vanilla sync; the clothes color through {@link ActorView}.
 *
 * <p>Generic over the entity class so this module never sees the server-side {@code Actor}: the
 * loaders instantiate it with that class.
 */
public final class ActorRenderer<T extends Mob & ActorView> extends HumanoidMobRenderer<T, ActorRenderState, ActorModel> {

    static final Identifier SKIN = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID,
            "textures/entity/actor/actor.png");
    private static final float SHADOW = 0.5f;

    public ActorRenderer(EntityRendererProvider.Context context) {
        super(context, new ActorModel(context.bakeLayer(ModelLayers.ZOMBIE_VILLAGER)),
                new ActorModel(context.bakeLayer(ModelLayers.ZOMBIE_VILLAGER_BABY)), SHADOW,
                VillagerRenderer.CUSTOM_HEAD_TRANSFORMS);
        addLayer(new ActorClothesLayer(this));
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.ZOMBIE_VILLAGER_ARMOR, context.getModelSet(), ActorModel::new),
                ArmorModelSet.bake(ModelLayers.ZOMBIE_VILLAGER_BABY_ARMOR, context.getModelSet(), ActorModel::new),
                context.getEquipmentRenderer()));
    }

    @Override
    public Identifier getTextureLocation(ActorRenderState state) {
        return SKIN;
    }

    @Override
    public ActorRenderState createRenderState() {
        return new ActorRenderState();
    }

    @Override
    public void extractRenderState(T actor, ActorRenderState state, float partialTick) {
        super.extractRenderState(actor, state, partialTick);
        state.clothesColor = actor.clothesColor();
    }
}
