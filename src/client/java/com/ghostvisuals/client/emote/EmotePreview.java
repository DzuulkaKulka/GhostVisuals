package com.ghostvisuals.client.emote;

import com.ghostvisuals.client.cosmetics.Back;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** You, small, doing one of the dances on the screen. */
public final class EmotePreview {

    private EmotePreview() {}

    /** Feet at {@code x}, {@code y}; {@code size} is one block. */
    public static void draw(GuiGraphicsExtractor ctx, int emote, float x, float y, float size, float turn) {
        draw(ctx, Emotes.PREVIEW - emote, x, y, size, turn, false, 1.35f, 2.35f);
    }

    /** You, standing still, with nothing that hides the skin or the cape. */
    public static void stand(GuiGraphicsExtractor ctx, float x, float y, float size, float turn) {
        draw(ctx, Back.PLAIN, x, y, size, turn, true, 1.35f, 2.35f);
    }

    /** The same with the thing on your back; that needs more room around. */
    public static void back(GuiGraphicsExtractor ctx, float x, float y, float size, float turn) {
        draw(ctx, Back.SHOWN, x, y, size, turn, true, 2.4f, 3.7f);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void draw(GuiGraphicsExtractor ctx, int id, float x, float y, float size, float turn, boolean bare, float wide, float tall) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || size < 2) return;
        EntityRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(player);
        EntityRenderState made = renderer.createRenderState();
        renderer.extractRenderState(player, made, 1f);
        if (!(made instanceof AvatarRenderState state)) return;
        if (bare) {
            state.headEquipment = state.chestEquipment = state.legsEquipment = state.feetEquipment = net.minecraft.world.item.ItemStack.EMPTY;
            //#if 26.2 1.21.11
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.rightArmPose = state.leftArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            //#else
            //$ state.rightHandItem.clear();
            //$ state.leftHandItem.clear();
            //#endif
            state.showCape = true;
            state.capeFlap = state.capeLean = state.capeLean2 = 0;
            state.attackTime = 0;
        }
        state.id = id;
        state.bodyRot = 180 + turn;
        state.yRot = 0;
        state.xRot = 0;
        state.walkAnimationPos = 0;
        state.walkAnimationSpeed = 0;
        state.swimAmount = 0;
        state.isCrouching = false;
        state.isFallFlying = false;
        state.isPassenger = false;
        state.isInvisible = false;
        state.hasRedOverlay = false;
        state.displayFireAnimation = false;
        state.deathTime = 0;
        state.pose = Pose.STANDING;
        state.nameTag = null;
        state.scale = 1;
        Quaternionf upright = new Quaternionf().rotationXYZ(.12f, 0, (float) Math.PI);
        //#if 26.2 1.21.11
        state.lightCoords = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        int half = Math.round(size * wide), top = Math.round(size * tall), bottom = Math.round(size * .55f);
        int left = Math.round(x) - half, up = Math.round(y) - top, height = top + bottom;
        // the picture is centred on the box, the feet belong a little above its lower edge
        Vector3f feet = new Vector3f((x - left - half) / size, (y - up - height / 2f) / size, 0);
        //#endif
        //#if 26.2
        ctx.entity(state, size, feet, upright, null, left, up, left + 2 * half, up + height);
        //#endif
        //#if 1.21.11
        //$ ctx.submitEntityRenderState(state, size, feet, upright, null, left, up, left + 2 * half, up + height);
        //#endif
        //#if 1.21.4
        //$ com.mojang.blaze3d.vertex.PoseStack stack = new com.mojang.blaze3d.vertex.PoseStack();
        //$ stack.last().pose().set(com.ghostvisuals.compat.Gui2d.stack(ctx).last().pose());
        //$ stack.translate(x, y, 60);
        //$ stack.scale(size, size, -size);
        //$ stack.mulPose(upright);
        //$ ctx.flush();
        //$ com.mojang.blaze3d.platform.Lighting.setupForEntityInInventory();
        //$ renderer.render(state, stack, ctx.bufferSource, 15728880);
        //$ ctx.flush();
        //$ com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        //$ if (bare) com.mojang.blaze3d.systems.RenderSystem.clear(256); // menus opened later belong on top of it
        //#endif
    }
}
