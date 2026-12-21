package com.astravisuals.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class AstraMark {
    private AstraMark() {}

    static void draw(GuiGraphicsExtractor g,float x,float y,float intro,int color,float alpha,boolean animate) {
        double phase = animate ? System.nanoTime()*2.5e-9 : 0;
        y += (float)Math.sin(phase)*1.25f;
        float a = alpha * Math.clamp(intro*2,0f,1f);
        int tint = Theme.mulAlpha(Theme.mix(color|0xff000000,0xffffffff,.28f),a);
        int dark = Theme.mulAlpha(0xff101016,a);
        RenderUtils.dot(g,x,y-2,12,Theme.mulAlpha(tint,.12f));
        RenderUtils.dot(g,x,y-2,9,tint);
        RenderUtils.rounded(g,x-9,y-2,18,9,1,tint);
        for(int i=-1;i<=1;i++) RenderUtils.dot(g,x+i*6,y+6+(float)Math.sin(phase+i)*.65f,3,tint);
        float eye = animate ? (float)Math.max(0,1-Math.pow(Math.max(0,Math.cos(phase*.7)),90)) : 1f;
        for(int i:new int[]{-1,1}) Sdf.line(g,x+i*3.2f,y-2-eye,x+i*3.2f,y-2+eye,3,dark);
        RenderUtils.dot(g,x,y+3,1.35f,dark);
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
