package com.drivebridge.launcher.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static artwork. The map shortcut is an illustration and contains no location or guidance. */
final class DriveArt extends View {
    private final boolean voice;
    private final boolean dim=Ui.palette()==com.drivebridge.launcher.core.Palette.NIGHT;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private Shader sky, light, shade;
    DriveArt(Context c,boolean voice) {
        super(c);
        this.voice=voice;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh) {
        if(w<=0 || h<=0)return;
        sky=new LinearGradient(0,h*.30f,w,0,new int[]{0xff004782,0xff007eb3,0xff00acbc},null,Shader.TileMode.CLAMP);
        shade=new LinearGradient(0,0,0,h,new int[]{0x00003267,0x00004987,0xff092558,0xff061a44},new float[]{0,.35f,.78f,1},Shader.TileMode.CLAMP);
        light=new LinearGradient(w*.37f,h*.74f,w*.31f,h*.55f,0xff1af1eb,0x0000bdd2,Shader.TileMode.CLAMP);
    }
    private void polygon(Canvas c,int color,float... xy) {
        path.reset();
        path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
        path.close();
        paint.setColor(color);
        c.drawPath(path,paint);
    }
    @Override protected void onDraw(Canvas c) {
        float w=getWidth(),h=getHeight();
        if(voice){
            paint.setColor(0xffffffff);
            paint.setShader(sky);
            c.drawPaint(paint);
            paint.setShader(shade);
            c.drawPaint(paint);
            c.save();
            path.reset();
            path.moveTo(w*.37f,h*.74f);
            path.cubicTo(w*.38f,h*.62f,w*.44f,h*.48f,w*.62f,h*.25f);
            path.lineTo(w,h*.2f);
            path.lineTo(w,h*.43f);
            path.close();
            c.clipPath(path);
            paint.setShader(light);
            c.drawPaint(paint);
            paint.setShader(null);
            c.restore();
            polygon(c,0xff063570,0,h*.98f,w*.37f,h*.74f,w,h*.43f,w,h,0,h);
            polygon(c,0xff102155,0,h*.58f,w,h*1.04f,0,h);
            polygon(c,0xe9091744,0,h*.98f,w*.4f,h*.76f,w*.84f,h,0,h);
            polygon(c,0x60035d88,w*.4f,h*.76f,w,h*.43f,w,h*.80f,w*.83f,h*.95f);
            if(dim)c.drawColor(0x66000319);
            return;
        }
        c.drawColor(dim?0xff243446:0xffe6ebef);
        c.save();
        c.rotate(21,w*.5f,h*.5f);
        paint.setStyle(Paint.Style.STROKE);
        for(int layer=0;layer<2;layer++){
            paint.setColor(layer==0?(dim?0xff1c2630:0xffccd3da):(dim?0xff405368:0xfffefefe));
            paint.setStrokeWidth((layer==0?2:0)+Ui.dp(getContext(),4));
            for(int i=-4;i<10;i++) {
                c.drawLine(w*i/6,-h,w*i/6,h*2,paint);
                c.drawLine(-w,h*i/5,w*2,h*i/5,paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(dim?0xff29594d:0xffb8e7d0);
        c.drawRoundRect(w*.51f,h*.215f,w*.658f,h*.388f,6,6,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(),13));
        paint.setColor(dim?0xff245477:0xffa9dafa);
        path.reset();
        path.moveTo(-w*.25f,h);
        path.cubicTo(w*.45f,h*.52f,w*.66f,h*.9f,w*1.18f,-h*.55f);
        c.drawPath(path,paint);
        paint.setStrokeWidth(Ui.dp(getContext(),8));
        paint.setColor(dim?0xff806f45:0xffffda97);
        c.drawLine(0,-h*.4f,w*.89f,h*1.1f,paint);
        c.restore();
    }
}
