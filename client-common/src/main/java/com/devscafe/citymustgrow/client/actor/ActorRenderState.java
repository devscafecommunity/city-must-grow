package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.protocol.ActorView;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What one frame of an actor needs: the humanoid pose plus its persona's clothes color. */
public final class ActorRenderState extends HumanoidRenderState {

    public int clothesColor = ActorView.DEFAULT_CLOTHES_COLOR;
    /** The skin it wears. */
    public net.minecraft.resources.Identifier skin = PeopleSkins.generated(ActorView.DEFAULT_OUTFIT, 0);
}
