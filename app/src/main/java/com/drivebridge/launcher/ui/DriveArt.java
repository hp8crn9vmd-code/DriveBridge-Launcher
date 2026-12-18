package com.drivebridge.launcher.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static artwork. Only provider widgets may display cartography. */
final class DriveArt extends View {
    private final boolean voice;
    private final boolean dim=Ui.palette()==com.drivebridge.launcher.core.Palette.NIGHT;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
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
        if(voice){
            bounds.set(0,0,getWidth(),getHeight());
            paint.setFilterBitmap(true);
            c.drawBitmap(Layers.VOICE,null,bounds,paint);
            if(dim)c.drawColor(0x66000319);
            return;
        }
        // The shortcut card has no location data. Use a neutral gradient, never a simulated map.
        bounds.set(0,0,getWidth(),getHeight());
        paint.setFilterBitmap(true);
        c.drawBitmap(Layers.BACKDROP,null,bounds,paint);
        c.drawColor(dim?0x66334a61:0x88507494);
    }
}
