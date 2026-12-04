package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Robe and sleeves, drawn over the body from a grayscale texture dyed with the persona's color,
 * the way vanilla layers a villager's biome and profession over its base skin.
 */
final class ActorClothesLayer extends RenderLayer<ActorRenderState, ActorModel> {

    static final Identifier CLOTHES = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID,
            "textures/entity/actor/actor_clothes.png");

    ActorClothesLayer(RenderLayerParent<ActorRenderState, ActorModel> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector nodeCollector, int packedLight, ActorRenderState state,
                       float yRot, float xRot) {
        coloredCutoutModelCopyLayerRender(getParentModel(), CLOTHES, poseStack, nodeCollector, packedLight, state,
                ARGB.opaque(state.clothesColor), 1);
    }
}
