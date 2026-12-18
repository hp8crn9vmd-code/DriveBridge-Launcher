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
    /** Fixed-size procedural gradients shared across rotations, with no frame callback. */
    private static final class Layers {
        static final Bitmap VOICE=make(true,324,261);
        static final Bitmap BACKDROP=make(false,128,72);
        static Bitmap make(boolean voice,int w,int h) {
            int[] pixels=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)
                pixels[y*w+x]=voice ? com.drivebridge.launcher.core.BoardColors.voice(x,y)
                        :com.drivebridge.launcher.core.BoardColors.background(x/(float)w,y/(float)h);
            return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        }
    }
    static android.graphics.drawable.Drawable backdrop(Context context) {
        var bg=new android.graphics.drawable.BitmapDrawable(context.getResources(),Layers.BACKDROP);
        bg.setFilterBitmap(true);
        bg.setGravity(android.view.Gravity.FILL);
        return bg;
    }
    private final Rect bounds=new Rect();
    DriveArt(Context c,boolean voice) {
        super(c);
        this.voice=voice;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas c) {
        float w=getWidth(),h=getHeight();
        if(voice){
            bounds.set(0,0,getWidth(),getHeight());
            paint.setFilterBitmap(true);
            c.drawBitmap(Layers.VOICE,null,bounds,paint);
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
