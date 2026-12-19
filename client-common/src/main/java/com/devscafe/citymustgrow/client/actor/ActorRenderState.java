package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.protocol.ActorView;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What one frame of an actor needs: the humanoid pose plus its persona's clothes color. */
public final class ActorRenderState extends HumanoidRenderState {

    public int clothesColor = ActorView.DEFAULT_CLOTHES_COLOR;
    /** The skin it wears. */
    public net.minecraft.resources.Identifier skin = PeopleSkins.generated(ActorView.DEFAULT_OUTFIT, 0);
    /**
     * Only on a screen ({@code client.figure.Figures}): the beast it rides, drawn under it in the same
     * picture so the horse hides the far leg; never set in the world, where vanilla draws the vehicle.
     */
    public net.minecraft.client.renderer.entity.state.@org.jspecify.annotations.Nullable EntityRenderState mount;
    /** Blocks the actor sits above its {@link #mount}'s feet. */
    public float seat;
}
