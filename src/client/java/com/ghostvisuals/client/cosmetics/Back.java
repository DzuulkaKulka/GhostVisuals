package com.ghostvisuals.client.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Things you wear on the back: wings, a backpack, a kite on a string, balloons. Only your own player has them and only
 * your game draws them, nothing is sent to the server.
 */
public final class Back {
    public static final int WHITE_WINGS = 0, PINK_WINGS = 1, BACKPACK = 2, KITE = 3, BALLOONS = 4;
    public static final String[] NAMES = {"White wings", "Pink wings", "Backpack", "Kite", "Balloons"};
    /** What the settings and the pictures call them. */
    private static final String[] FILES = {"white_wings", "pink_wings", "backpack", "kite", "balloons"};
    /** The figure in the menu is drawn as a player with one of these numbers: with the thing on the back, or without it. */
    public static final int SHOWN = -2000, PLAIN = -2001;

    private static final Identifier WHITE = texture("wings_white"), PINK = texture("wings_pink"), LEATHER = texture("backpack");
    private static final Map<String, BackShape> SHAPES = new HashMap<>();

    private Back() {}

    // ── what is worn ──────────────────────────────────────────────────

    /** The number of the thing on your back, or -1. */
    public static int worn() {
        String name = Cosmetics.back();
        for (int i = 0; i < FILES.length; i++) {
            if (FILES[i].equals(name)) return i;
        }
        return -1;
    }

    /** Puts the thing on; -1 takes everything off. */
    public static void wear(int item) {
        Cosmetics.setBack(item < 0 ? "" : FILES[item]);
    }

    /** Hangs in the world on strings instead of sitting on the body. */
    public static boolean flies(int item) {
        return item == KITE || item == BALLOONS;
    }

    public static String picture(int item) {
        return "back/" + FILES[item];
    }

    // ── how the wings move ────────────────────────────────────────────

    /** Follows what you do, always a little late, so nothing ever jumps. */
    private static final class Motion {
        long last;
        double phase;
        float open = .42f, rate = 1.6f, strength = .16f;

        void step(float open, float rate, float strength) {
            long now = System.nanoTime();
            float dt = last == 0 ? .1f : Math.min(.1f, (now - last) / 1e9f), by = 1 - (float) Math.exp(-8 * dt);
            last = now;
            this.open += (open - this.open) * by * .8f;
            this.rate += (rate - this.rate) * by;
            this.strength += (strength - this.strength) * by;
            phase += this.rate * dt;
        }

        float beat(float ago) {
            return strength * (float) Math.sin(phase - ago);
        }
    }

    private static final Motion REAL = new Motion(), MENU = new Motion();

    private static void follow(LocalPlayer player, AvatarRenderState state) {
        double up = player.getDeltaMovement().y;
        boolean flying = player.getAbilities().flying;
        if (player.isFallFlying()) REAL.step(1, 1.8f, .22f);
        else if (player.isSwimming() || player.isPassenger() || player.isShiftKeyDown() && !flying) REAL.step(.05f, 1.6f, .05f);
        else if (flying) REAL.step(.9f, up > .1 ? 11 : 8, .75f);
        else if (!player.onGround() && !player.isInWater() && !player.onClimbable()) REAL.step(.95f, up > 0 ? 13 : 7, up > 0 ? .95f : .6f);
        else if (state.walkAnimationSpeed > .1f) REAL.step(player.isSprinting() ? .55f : .45f, player.isSprinting() ? 5.5f : 3.2f, player.isSprinting() ? .45f : .3f);
        else REAL.step(.42f, 1.6f, .16f);
    }

    // ── drawing ───────────────────────────────────────────────────────

    private static boolean mine(int id) {
        if (id == SHOWN) return true;
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getId() == id;
    }

    private static boolean glider(ItemStack stack) {
        return stack.has(DataComponents.GLIDER);
    }

    /** Whether our wings are there instead of the elytra of this player. */
    public static boolean replacesElytra(int id) {
        int worn = worn();
        return (worn == WHITE_WINGS || worn == PINK_WINGS) && mine(id);
    }

    /** Draws the thing on the back of this player. True when it takes the place of the cape. */
    public static boolean submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, ModelPart body) {
        int worn = worn();
        if (worn < 0 || state.isInvisible || !mine(state.id)) return false;
        boolean menu = state.id == SHOWN;
        if (flies(worn) && !menu || worn == BACKPACK && glider(state.chestEquipment)) return false;
        boolean armour = !state.chestEquipment.isEmpty() && !glider(state.chestEquipment);

        pose.pushPose();
        body.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        if (worn == BACKPACK) {
            // it hops a little with every step
            float speed = Math.min(1, state.walkAnimationSpeed), step = state.walkAnimationPos * .6662f;
            Matrix4f pack = new Matrix4f().translate(0, -Math.abs((float) Math.sin(step)) * .5f * speed, armour ? 1 : 0)
                    .rotateZ((float) Math.sin(step) * .035f * speed);
            Matrix4f straps = armour ? new Matrix4f().translate(0, -.9f, 0).scale(1, 1.07f, 1.5f) : new Matrix4f();
            draw(pose, collector, LEATHER, light, .4f, sink -> {
                shape("backpack").part(sink, "pack", pack);
                shape("backpack").part(sink, "straps", straps);
            });
        } else if (worn == KITE) {
            draw(pose, collector, Kite.TEXTURE, light, .6f, Kite::inMenu);
        } else if (worn == BALLOONS) {
            draw(pose, collector, Balloons.TEXTURE, light, .5f, Balloons::inMenu);
        } else {
            Motion motion = menu ? MENU : REAL;
            LocalPlayer player = Minecraft.getInstance().player;
            if (menu || player == null) motion.step(.62f, 1.9f, .3f);
            else follow(player, state);
            draw(pose, collector, worn == WHITE_WINGS ? WHITE : PINK, light, .5f,
                    sink -> shape("wings").wings(sink, new Matrix4f(), motion.open, motion.beat(0), motion.beat(.7f), armour ? 1 : 0));
        }
        pose.popPose();
        return worn == BACKPACK;
    }

    private record Piece(float[] corners, Matrix4f at, boolean mirrored) {}

    /**
     * The shape is put together now; the game asks for the corners later.
     *
     * @param soft how much every side is lit as if it faced up, so that feathers do not go grey in the shade
     */
    static void draw(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light, float soft, Consumer<BackShape.Sink> shape) {
        List<Piece> pieces = new ArrayList<>();
        shape.accept((corners, at, mirrored) -> pieces.add(new Piece(corners, new Matrix4f(at), mirrored)));
        collector.submitCustomGeometry(pose, RenderTypes.itemCutout(texture), (last, buffer) -> {
            Matrix4f m = new Matrix4f();
            Vector3f p = new Vector3f(), n = new Vector3f();
            Vector3f up = last.pose().transformDirection(new Vector3f(0, -1, 0)).normalize();
            for (Piece piece : pieces) {
                m.set(last.pose()).mul(piece.at);
                float[] v = piece.corners;
                for (int quad = 0; quad < v.length; quad += 32) {
                    m.transformDirection(v[quad + 5], v[quad + 6], v[quad + 7], n).normalize();
                    if (soft > 0) n.lerp(up, soft).normalize();
                    for (int k = 0; k < 4; k++) {
                        // the shapes go clockwise, the game wants the other way: 1.21.11 lights a side by it
                        int i = quad + 8 * (piece.mirrored ? k : 3 - k);
                        m.transformPosition(v[i], v[i + 1], v[i + 2], p);
                        buffer.addVertex(p.x, p.y, p.z, -1, v[i + 3], v[i + 4], OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
                    }
                }
            }
        });
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("ghostvisuals", "back/" + name + ".png");
    }

    static BackShape shape(String name) {
        return SHAPES.computeIfAbsent(name, n -> {
            try (InputStream in = Back.class.getResourceAsStream("/assets/ghostvisuals/back/" + n + ".json")) {
                return new BackShape(in);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
