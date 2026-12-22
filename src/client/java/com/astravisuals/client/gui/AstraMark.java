package com.astravisuals.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class AstraMark {
    private AstraMark() {}

    private static final Identifier ECHO = layer("echo"), BODY = layer("body"), SHADE = layer("shade"),
            FACE = layer("face");
    /** Edge of the textured square the ghost is drawn in, in GUI units. */
    private static final float SIZE = 30f;

    private static Identifier layer(String name) {
        return Identifier.fromNamespaceAndPath("astravisuals", "textures/logo/" + name + ".png");
    }

    /** The Ghost mark, centred on (x, y - 1). The layers are white, so the theme colour can tint them. */
    static void draw(GuiGraphicsExtractor g,float x,float y,float intro,int color,float alpha,boolean animate) {
        double phase = animate ? System.nanoTime()*2.5e-9 : 0;
        float a = alpha * Math.clamp(intro*2,0f,1f);
        float left = x - SIZE/2f + 1f;
        float top = y - 1f - SIZE/2f + (float)Math.sin(phase)*1.25f;
        int accent = color | 0xff000000;
        // the trail follows a moment behind the body
        float lag = animate ? (float)(Math.sin(phase - .9) - Math.sin(phase))*1.25f : 0f;
        ImgSdf.draw(g,ECHO,left,top+lag,SIZE,SIZE,0,Theme.mulAlpha(Theme.mix(accent,0xffffffff,.12f),a));
        ImgSdf.draw(g,BODY,left,top,SIZE,SIZE,0,Theme.mulAlpha(0xffffffff,a));
        ImgSdf.draw(g,SHADE,left,top,SIZE,SIZE,0,Theme.mulAlpha(Theme.isMono() ? 0xff8f95b4 : accent,a));
        float open = animate ? (float)Math.max(.12,1-Math.pow(Math.max(0,Math.cos(phase*.7)),90)) : 1f;
        float eyes = SIZE*.39f;
        ImgSdf.draw(g,FACE,left,top+eyes*(1-open),SIZE,SIZE*open,0,Theme.mulAlpha(0xffffffff,a));
    }

    /** The animated mark at HUD size; {@code size} is the edge of the square it is drawn in. */
    public static void small(GuiGraphicsExtractor g, float cx, float cy, float size, float alpha) {
        if (alpha <= .02f) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(size / SIZE, size / SIZE);
        draw(g, -1f, 1f, 1f, Theme.highlight(), alpha, Theme.guiAnimations());
        pose.popMatrix();
    }

    public static void title(GuiGraphicsExtractor g,int width,float opacity) {
        float y = g.guiHeight()/4f+8;
        draw(g,width/2f,y-20,1,Theme.accent(),opacity,Theme.guiAnimations());
        RenderUtils.textCenteredX(g,Msdf.Face.MEDIUM,"GhostVisuals",width/2f,y+4,Theme.mulAlpha(0xffffffff,opacity),1.48f);
    }

    public static void backdrop(GuiGraphicsExtractor g,int width) {
        float y=g.guiHeight()/4f+8;
        int accent=Theme.accent() | 0xff000000;
        g.fillGradient(0,0,width,g.guiHeight(),Theme.mix(0xff111218,accent,.075f),0xff060709);
        float left=width/2f-116, top=y-41;
        float height=Math.min(218,g.guiHeight()-top-14);
        RenderUtils.roundedGradient(g,left,top,232,height,17,Theme.mix(0xff424349,accent,.18f),0xff23242a);
        RenderUtils.roundedGradient(g,left+1,top+1,230,height-2,16,Theme.mix(0xff1a1b20,accent,.05f),0xff0c0d10);
    }
}
