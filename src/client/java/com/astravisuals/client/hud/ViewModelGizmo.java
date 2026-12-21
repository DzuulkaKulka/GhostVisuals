package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.modules.visuals.ViewModel;
import com.astravisuals.client.module.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;

import com.astravisuals.client.gui.Sdf;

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
    private static double x0,y0,lastAngle,angle;
    private static final float[] initial = new float[2];
    private ViewModelGizmo() {}
    public static boolean visible(){ return ViewModel.editorVisible(); }
    public static boolean dragging(){ return active>=0; }
    private static NumberSetting value(int hand,int index){ return ViewModel.value(HAND[hand],index); }
    private static float x(int i,int w){
        if(w<236) return w*(i==0?.25f:.75f);
        float shift=value(i,0).get()*40;
        return Math.clamp(w*(i==0?.24f:.76f)+shift, i*w*.5f+59,(i+1)*w*.5f-59);
    }
    private static float y(int i,int h){
        if(h<129) return h*.5f;
        return Math.clamp(h*.65f-value(i,1).get()*40,62f,h-67f);
    }
    private static double theta(double x,double y,int a){
        return Math.atan2(y/RY[a],x/RX[a]);
    }
    private static int pick(double x,double y){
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
    public static boolean click(double mx,double my,int button,int w,int h){
        if(!visible() || button!=0) return false;
        int i=mx<w*.5?0:1;
        double dx=mx-x(i,w),dy=my-y(i,h);
        if(badge(dx,dy)){
            if(dx>20) { ViewModel.reset(HAND[i]); if(linked) ViewModel.reset(HAND[1-i]); }
            else if(dx< -12) linked=!linked;
            return true;
        }
        axis=pick(dx,dy);
        if(axis<0) return false;
        active=i;
        for(int j=0;j<2;j++) initial[j]=value(j,axis).get();
        x0=axis<3?mx:x(i,w);
        y0=axis<3?my:y(i,h);
        angle=0;
        if(axis>=3) lastAngle=theta(dx,dy,axis-3);
        return true;
    }
    public static boolean drag(double mx,double my){
        if(!dragging()) return false;
        double dx=mx-x0,dy=my-y0;
        float delta;
        if(axis<3) delta=(float)(dx*DX[axis]+dy*DY[axis])*.0125f;
        else {
            if(Math.hypot(dx,dy)<4) return true;
            double current=theta(dx,dy,axis-3);
            angle+=Math.IEEEremainder(current-lastAngle,Math.TAU);
            lastAngle=current;
            delta=(float)-Math.toDegrees(angle);
        }
        for(int j=0;j<2;j++) if(linked || j==active){
            float next=initial[j]+delta;
            if(axis>=3) next=(float)Math.IEEEremainder(next,360);
            value(j,axis).set(next);
        }
        return true;
    }
    public static boolean release(){
        boolean was=dragging();
        active=-1;
        return was;
    }
    public static boolean scroll(double mx,double my,double amount,int w,int h){
        if(!visible()) return false;
        int i=mx<w*.5?0:1;
        double dx=mx-x(i,w),dy=my-y(i,h);
        if(!badge(dx,dy) && Math.hypot(dx,dy)>57) return false;
        for(int j=0;j<2;j++) if(linked || j==i){
            NumberSetting scale=value(j,6);
            scale.set(scale.get()+(float)amount*.04f);
        }
        return true;
    }
    private static void label(GuiGraphicsExtractor ctx,String text,float x,float y,int color){
        var face=Msdf.Face.MEDIUM;
        HudStyle.text(ctx,face,text,x-HudStyle.width(face,text,7)/2,y,color,7);
    }
    public static void render(GuiGraphicsExtractor ctx,int w,int h,int mx,int my){
        if(!visible()){release();return;}
        for(int i=0;i<2;i++){
            float cx=x(i,w),cy=y(i,h);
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
            RenderUtils.dot(ctx,cx,cy,2.7f,0xffffffff);
            HudStyle.surface(ctx,cx-53,cy+45,106,17,8,HudStyle.PANEL,1);
            label(ctx,linked?"Both":"Single",cx-32,cy+53.5f,linked?Theme.accent():HudStyle.INK);
            label(ctx,Math.round(value(i,6).get()*100)+"%",cx+4,cy+53.5f,HudStyle.INK);
            label(ctx,"Reset",cx+36,cy+53.5f,HudStyle.MUTED);
            if(hot>=0){
                String t=(hot<3?"Move ":"Turn ")+"XYZ".charAt(hot%3)+"  "+value(i,hot).display();
                HudStyle.surface(ctx,cx-41,cy-22,82,14,7,HudStyle.PANEL,1);
                label(ctx,t,cx,cy-15,HudStyle.INK);
            }
        }
    }
}
