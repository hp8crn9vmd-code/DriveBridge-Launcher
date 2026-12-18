package com.drivebridge.launcher.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Decorative voice waves and road illustration. Never shows a position, route or traffic. */
final class DriveArt extends View {
    private final boolean voice;
    private final boolean dim = Ui.palette() == com.drivebridge.launcher.core.Palette.NIGHT;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Shader base, glow;
    private final float radius;

    DriveArt(Context context, boolean voice) {
        super(context);
        this.voice = voice;
        radius = Ui.dp(context, 22);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w <= 0 || h <= 0) return;
        int[] colors = voice ? new int[]{0xff102666,0xff174db7,0xff168fc5}
                : new int[]{0xff102339,0xff173a50,0xff126064};
        base = new LinearGradient(0,0,w*.72f,h,colors,null,Shader.TileMode.CLAMP);
        glow = new RadialGradient(w*.76f,h*.81f,Math.max(w,h)*.64f,
                voice ? 0x9963eaff : 0x6640d9b3,0x00000000,Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w=getWidth(), h=getHeight();
        path.reset();
        path.addRoundRect(0,0,w,h,radius,radius,Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(base);
        canvas.drawPaint(paint);
        paint.setShader(glow);
        canvas.drawPaint(paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (voice) {
            paint.setStrokeWidth(Math.max(1,h*.004f));
            for (int i=0;i<20;i++) {
                float f=i/19f;
                paint.setColor(Color.argb(45+i*4,135,242,255));
                path.reset();
                path.moveTo(-w*.08f,h*(.57f+f*.4f));
                path.cubicTo(w*.27f,h*(1.45f-f*.6f),w*.68f,h*(.15f+f*.84f),w*1.1f,h*(.86f-f*.34f));
                canvas.drawPath(path,paint);
            }
        } else {
            // A perspective highway, deliberately distinct from a live navigation surface.
            paint.setColor(0x343de9cd);
            paint.setStrokeWidth(h*.005f);
            for (int i=-3;i<=6;i++) canvas.drawLine(w*.75f,h*.34f,w*i*.28f,h,paint);
            for (int i=1;i<=6;i++) {
                float y=h*(.34f+i*i*.018f);
                canvas.drawLine(0,y,w,y,paint);
            }
            path.reset();
            path.moveTo(w*.74f,h*.32f);
            path.cubicTo(w*.65f,h*.57f,w*1.22f,h*.53f,w*.69f,h*1.13f);
            path.lineTo(w*.12f,h*1.13f);
            path.cubicTo(w*1.20f,h*.55f,w*.59f,h*.62f,w*.74f,h*.32f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff103956);
            canvas.drawPath(path,paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(h*.009f);
            paint.setColor(0xff61efd8);
            canvas.drawPath(path,paint);
            path.reset();
            path.moveTo(w*.74f,h*.34f);
            path.cubicTo(w*.62f,h*.57f,w*1.22f,h*.56f,w*.43f,h*1.1f);
            paint.setColor(0xbee4ffff);
            paint.setPathEffect(new DashPathEffect(new float[]{h*.06f,h*.05f},0));
            canvas.drawPath(path,paint);
            paint.setPathEffect(null);
        }
        if (dim) canvas.drawColor(0x77051120);
        canvas.restore();
    }
}
