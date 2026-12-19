package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.layout.Stage;
import com.devscafe.citymustgrow.ui.layout.Turn;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * Someone whole, in 3D, on a stage of its own (decision ui-kit §figuras, after Mount &amp; Blade's
 * party and inventory screens): their body as the game draws it, with what they wear and hold, on
 * the beast they ride; as big as the box allows ({@link Stage}), swaying gently, turned round by
 * dragging it ({@link Turn}). What it shows may change while the screen is open (the row picked in a
 * list): it is read every frame, and a new someone starts at rest again. Nothing on the stage when
 * there is no one.
 */
public final class Figure extends Widget {

    /** How far the stage looks down on the figure, degrees. */
    static final float PITCH = 8;
    /** The warm light on the stage's floor, at its brightest (ARGB). */
    static final int FLOOR_LIGHT = 0x48D8A868;

    /**
     * Someone to show.
     *
     * @param who    who they are: a new one starts at rest again
     * @param state  their body as the game draws it, facing the player
     * @param height blocks from their feet (or their beast's hooves) to the top of their head
     * @param width  blocks they take at most however they are turned
     * @param rest   degrees they rest turned by (a rider shows their horse's flank)
     */
    public record Model(Object who, EntityRenderState state, float height, float width, float rest) {

        public Model {
            Objects.requireNonNull(who, "who");
            Objects.requireNonNull(state, "state");
        }
    }

    private final Supplier<Optional<Model>> model;
    private final int width;
    private final int height;
    private Object shown;
    private Turn turn = new Turn(0, 0);
    private int headroom;

    Figure(Ui ui, Supplier<Optional<Model>> model, int width, int height) {
        super(ui);
        this.model = model;
        this.width = width;
        this.height = height;
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(Math.min(width, maxWidth), height);
    }

    /** Keeps {@code pixels} at the stage's top clear of the figure: room for words written over it. */
    public Figure headroom(int pixels) {
        headroom = Math.max(0, pixels);
        return this;
    }

    /** Which way the figure faces now (client tests). */
    public float yaw() {
        return turn.yaw(net.minecraft.util.Util.getMillis());
    }

    /** Whether someone is on the stage now. */
    public boolean showing() {
        return model.get().isPresent();
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        canvas.frame(Frame.STAGE, box);
        var inside = box.inset(ui.theme().inside(Frame.STAGE));
        // Torchlight on the floor, fading up into the dark.
        int floor = inside.height() / 2;
        canvas.gradient(new com.devscafe.citymustgrow.ui.layout.Rect(inside.x(), inside.bottom() - floor, inside.width(), floor),
                FLOOR_LIGHT & 0x00FFFFFF, FLOOR_LIGHT);
        model.get().ifPresent(found -> {
            if (!found.who().equals(shown)) {
                shown = found.who();
                turn = new Turn(found.rest(), net.minecraft.util.Util.getMillis());
            }
            int top = Math.min(headroom, inside.height());
            var room = new com.devscafe.citymustgrow.ui.layout.Rect(inside.x(), inside.y() + top, inside.width(), inside.height() - top);
            var fit = Stage.fit(room.width(), room.height(), found.height(), found.width());
            if (fit.shown()) {
                canvas.figure(found.state(), room, fit, turn.yaw(net.minecraft.util.Util.getMillis()), PITCH);
            }
        });
    }

    @Override
    public boolean click(double x, double y, int button) {
        return button == 0 && showing();
    }

    @Override
    public boolean drag(double x, double y, double dx, double dy) {
        turn.drag(dx);
        return true;
    }
}
