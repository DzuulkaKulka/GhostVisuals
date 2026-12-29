package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.modules.visuals.ViewModel;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;

import com.ghostvisuals.client.gui.Sdf;
import org.lwjgl.glfw.GLFW;

/** Screen-space handles. The same ellipse defines drawing, picking and angular motion. */
public final class ViewModelGizmo {
    private static final HumanoidArm[] HAND = {HumanoidArm.LEFT, HumanoidArm.RIGHT};
    private static final int[] COLOR = {0xffff626b,0xff65e698,0xff65a6ff};
    private static final float[] DX = {1,0,-.7071f}, DY = {0,-1,.7071f};
    private static final float[] RX = {13,34,39}, RY = {34,13,39};
    private static final int STEPS = 48;
    private static final float[] COS = new float[STEPS+1], SIN = new float[STEPS+1];
    static {
        for(int i=0;i<=STEPS;i++){
            COS[i]=(float)Math.cos(i*Math.TAU/STEPS);
            SIN[i]=(float)Math.sin(i*Math.TAU/STEPS);
        }
    }
    private static boolean linked = true;
    private static int active = -1, axis;
    private static final int XY=7;
    private static double px,py,cx0,cy0,units,current,second;
    private static int previousHand=-1,previousAxis;
    private static long clicked;
    private static double clickX,clickY;
    private static long clearUntil;
    /** While the presets are clicked through, the handle waits under the mouse instead of moving along. */
    private static int pinned=-1;
    private static float pinX,pinY;
    private ViewModelGizmo() {}
    public static boolean visible(){ return ViewModel.editorVisible(); }
    public static boolean dragging(){ return active>=0; }
    /** The chat steps aside while a handle is held or the size changes, and shortly after. */
    public static boolean hidesChat(){ return visible() && (dragging() || System.nanoTime()-clearUntil<0); }
    private static void clear(long millis){ clearUntil=System.nanoTime()+millis*1_000_000L; }
    private static NumberSetting value(int hand,int index){ return ViewModel.value(HAND[hand],index); }
    // Inverse of the fixed 70 degree vertical hand projection.
    private static float unitsPerPixel(int i,int h){
        return Math.max(.05f,.72f-value(i,2).get()) * (float)(2*Math.tan(Math.toRadians(35))) / Math.max(1,h);
    }
    private static float x(int i,int w,int h){
        if(pinned==i) return Math.min(pinX,w);
        float gx=(i==0?-.56f:.56f)+value(i,0).get();
        float margin=Math.min(60,w*.5f);
        return Math.clamp(w*.5f+gx/unitsPerPixel(i,h),margin,w-margin);
    }
    private static float y(int i,int h){
        if(pinned==i) return Math.min(pinY,h);
        // the lower margin keeps the badge clear of the chat line and of the buttons in the HUD editor
        return Math.clamp(h*.5f+(.52f-value(i,1).get())/unitsPerPixel(i,h),Math.min(64,h*.5f),Math.max(h-114,h*.5f));
    }
    private static double theta(double x,double y,int a){
        return Math.atan2(y/RY[a],x/RX[a]);
    }
    private static int pick(double x,double y){
        if(Math.hypot(x,y)<=6) return XY;
        for(int a=0;a<3;a++){
            double along=x*DX[a]+y*DY[a];
            if(along>=42 && along<=59 && Math.abs(x*DY[a]-y*DX[a])<=6) return a;
        }
        double best=4;
        int result=-1;
        for(int a=0;a<3;a++){
            double t=theta(x,y,a);
            double d=Math.hypot(x-RX[a]*Math.cos(t),y-RY[a]*Math.sin(t));
            if(d<best){best=d;result=a+3;}
        }
        for(int a=0;a<3;a++){
            double along=x*DX[a]+y*DY[a],d=Math.abs(x*DY[a]-y*DX[a]);
            if(along>5 && along<43 && d<best){best=d;result=a;}
        }
        return result;
    }
    private static boolean badge(double dx,double dy){
        return Math.abs(dx)<=53 && dy>=45 && dy<=62;
    }
    private static boolean presets(double dx,double dy){
        return Math.abs(dx)<=53 && dy>=65 && dy<=82;
    }
    private static int target(double mx,double my,int w,int h,boolean wheel){
        int result=-1;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<2;i++){
            double dx=mx-x(i,w,h),dy=my-y(i,h),distance=Math.hypot(dx,dy);
            if(distance<best && (badge(dx,dy) || presets(dx,dy) || (wheel?distance<=57:pick(dx,dy)>=0))){
                best=distance;
                result=i;
            }
        }
        return result;
    }
    private static void set(int i,int a,double next){
        NumberSetting setting=value(i,a);
        setting.set((float)next);
        if(linked) value(1-i,a).set((a==0 || a==4 || a==5)?-setting.get():setting.get());
    }
    private static float sensitivity(){
        long window=Minecraft.getInstance().getWindow().handle();
        return (GLFW.glfwGetKey(window,GLFW.GLFW_KEY_LEFT_SHIFT)==GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window,GLFW.GLFW_KEY_RIGHT_SHIFT)==GLFW.GLFW_PRESS)?.2f:1f;
    }
    public static boolean click(double mx,double my,int button,int w,int h){
        if(!visible() || button!=0) return false;
        release();
        int i=target(mx,my,w,h,false);
        if(i<0){previousHand=-1;return false;}
        cx0=x(i,w,h);
        cy0=y(i,h);
        double dx=mx-cx0,dy=my-cy0;
        if(badge(dx,dy)){
            previousHand=-1;
            if(dx>20) { ViewModel.reset(HAND[i]); if(linked) ViewModel.reset(HAND[1-i]); }
            else if(dx< -12) linked=!linked;
            return true;
        }
        if(presets(dx,dy)){
            previousHand=-1;
            pinX=(float)cx0;
            pinY=(float)cy0;
            pinned=i;
            ViewModel.nextPreset(HAND[i],linked,dx<-20?-1:1);
            clear(900);
            return true;
        }
        axis=pick(dx,dy);
        long now=System.nanoTime();
        if(axis!=XY && previousHand==i && previousAxis==axis && now-clicked<300_000_000L
                && Math.hypot(mx-clickX,my-clickY)<=4){
            set(i,axis,0);
            previousHand=-1;
            return true;
        }
        previousHand=active=i;
        previousAxis=axis;
        clicked=now;
        clickX=px=mx;
        clickY=py=my;
        units=unitsPerPixel(i,h);
        current=value(i,axis==XY?0:axis).get();
        second=value(i,1).get();
        return true;
    }
    public static boolean drag(double mx,double my){
        if(!dragging()) return false;
        if(!visible()) return release();
        double dx=mx-px,dy=my-py;
        if(dx==0 && dy==0) return true;
        if(Math.hypot(mx-clickX,my-clickY)>3) previousHand=-1;
        double rate=sensitivity();
        if(axis==XY){
            current+=dx*units*rate;
            second-=dy*units*rate;
            if(dx!=0) set(active,0,current);
            if(dy!=0) set(active,1,second);
        } else if(axis<3){
            double delta=(dx*DX[axis]+dy*DY[axis])*units*rate;
            if(delta!=0) set(active,axis,current+=delta);
        } else if(Math.hypot(mx-cx0,my-cy0)>4 && Math.hypot(px-cx0,py-cy0)>4){
            double arc=theta(mx-cx0,my-cy0,axis-3)-theta(px-cx0,py-cy0,axis-3);
            // Positive screen Y points down. Unwrap the angle across +/- pi.
            current-=Math.toDegrees(Math.IEEEremainder(arc,Math.TAU))*rate;
            set(active,axis,Math.IEEEremainder(current,360));
        }
        px=mx;
        py=my;
        return true;
    }
    public static boolean release(){
        boolean was=dragging();
        active=-1;
        if(was) clear(300);
        return was;
    }
    public static boolean scroll(double mx,double my,double amount,int w,int h){
        if(!visible()) return false;
        int i=target(mx,my,w,h,true);
        if(i<0) return false;
        set(i,6,value(i,6).get()+amount*.04*sensitivity());
        clear(900);
        return true;
    }
    private static void label(GuiGraphicsExtractor ctx,String text,float x,float y,int color){
        var face=Msdf.Face.MEDIUM;
        HudStyle.text(ctx,face,text,x-HudStyle.width(face,text,7)/2,y,color,7);
    }
    public static void render(GuiGraphicsExtractor ctx,int w,int h,int mx,int my){
        if(!visible()){release();pinned=-1;return;}
        if(pinned>=0 && !(Math.abs(mx-pinX)<=53 && my-pinY>=45 && my-pinY<=82)) pinned=-1;
        for(int i=0;i<2;i++){
            float cx=x(i,w,h),cy=y(i,h);
            int hot=dragging()?(i==active || linked?axis:-1):pick(mx-cx,my-cy);
            RenderUtils.dot(ctx,cx,cy,40,0x56101620);
            for(int a=0;a<3;a++){
                boolean lit=hot==a+3;
                for(int n=0;n<STEPS;n++){
                    Sdf.line(ctx,cx+RX[a]*COS[n],cy+RY[a]*SIN[n],
                            cx+RX[a]*COS[n+1],cy+RY[a]*SIN[n+1],lit?2.3f:1.35f,
                            Theme.mulAlpha(COLOR[a],lit?1f:n<STEPS/2?.94f:.61f));
                }
            }
            for(int a=0;a<3;a++){
                float u=DX[a],v=DY[a],ex=cx+u*52,ey=cy+v*52;
                Sdf.line(ctx,cx,cy,ex,ey,hot==a?2.6f:1.6f,COLOR[a]);
                for(int d:new int[]{-1,1})
                    Sdf.line(ctx,ex,ey,ex-6*u+d*3*v,ey-6*v-d*3*u,2,COLOR[a]);
                label(ctx,"XYZ".substring(a,a+1),cx+u*52+v*8,cy+v*52-u*8,COLOR[a]);
            }
            RenderUtils.dot(ctx,cx,cy,hot==XY?6f:4f,hot==XY?Theme.accent():0xffffffff);
            HudStyle.surface(ctx,cx-53,cy+45,106,17,8,HudStyle.PANEL,1);
            label(ctx,linked?"Both":"Single",cx-32,cy+53.5f,linked?Theme.accent():HudStyle.INK);
            label(ctx,Math.round(value(i,6).get()*100)+"%",cx+4,cy+53.5f,HudStyle.INK);
            label(ctx,"Reset",cx+36,cy+53.5f,HudStyle.MUTED);
            boolean over=presets(mx-cx,my-cy);
            HudStyle.surface(ctx,cx-53,cy+65,106,17,8,HudStyle.PANEL,1);
            for(int d:new int[]{-1,1}){
                int ink=over && (d<0)==(mx-cx<-20)?Theme.accent():HudStyle.MUTED;
                for(int e:new int[]{-1,1}) Sdf.line(ctx,cx+d*44+d*1.5f,cy+73.5f,cx+d*44-d*1.5f,cy+73.5f+e*3,1.2f,ink);
            }
            label(ctx,Lang.t(ViewModel.presetName(HAND[i],linked)),cx,cy+73.5f,HudStyle.INK);
            if(hot>=0){
                String t=hot==XY?"Move XY":(hot<3?"Move ":"Turn ")+"XYZ".charAt(hot%3)+"  "+value(i,hot).display();
                HudStyle.surface(ctx,cx-41,cy-22,82,14,7,HudStyle.PANEL,1);
                label(ctx,t,cx,cy-15,HudStyle.INK);
            }
        }
    }
}
