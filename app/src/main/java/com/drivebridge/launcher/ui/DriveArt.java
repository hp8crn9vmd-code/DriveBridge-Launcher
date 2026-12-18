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
        // Decorative city blocks only. Keep live directions and location exclusive to the provider.
        c.save();
        c.scale(w/267f,h/165f);
        c.drawColor(dim?0xff243446:0xfff2f4f7);
        c.save();
        c.rotate(22,130,78);
        paint.setStyle(Paint.Style.FILL);
        for(int i=-2;i<10;i++)for(int j=-4;j<9;j++) {
            float x=i*38f, y=j*25f;
            paint.setColor((i==6 && j==1 || i==1 && j==6)
                    ?(dim?0xff255953:0xffade9d4):(dim?0xff354556:0xffe6eaf0));
            c.drawRoundRect(x+4,y+4,x+34,y+21,2,2,paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        for(int layer=0;layer<2;layer++) {
            paint.setColor(layer==0?(dim?0xff18212c:0xffcfd6de):(dim?0xff506173:0xffffffff));
            paint.setStrokeWidth(layer==0?6:4);
            for(int i=-4;i<12;i++){
                c.drawLine(i*38,-95,i*38,270,paint);
                c.drawLine(-80,i*25,360,i*25,paint);
            }
        }
        c.restore();
        path.reset();
        path.moveTo(130,176);
        path.cubicTo(175,97,215,171,277,73);
        path.moveTo(207,-15);
        path.lineTo(143,177);
        path.moveTo(44,-12);
        path.lineTo(12,46);
        path.lineTo(130,176);
        paint.setStrokeWidth(9);
        paint.setColor(dim?0xff1b2839:0xffc6cdd4);
        c.drawPath(path,paint);
        paint.setStrokeWidth(7);
        paint.setColor(dim?0xff596876:0xffffffff);
        c.drawPath(path,paint);
        c.restore();
    }
}
