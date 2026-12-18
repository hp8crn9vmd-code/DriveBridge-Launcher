package com.drivebridge.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.RailFold;

/** Only the artwork folds. Click delivery, long press and accessibility stay with ImageButton. */
final class RailButton extends ImageButton {
    private final int symbol;
    private final Drawable artwork;
    private final ValueAnimator animation=ValueAnimator.ofFloat(0f,1f);
    private final Paint shade=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] source=new float[8], projected=new float[8];
    private final Matrix transform=new Matrix();
    private final RectF region=new RectF();
    private boolean reduced=true, tracking;
    private float fold;

    RailButton(Context context,int icon,int label) {
        super(context);
        symbol=icon;
        artwork=context.getDrawable(icon).mutate();
        artwork.setBounds(0,0,128,128);
        setImageResource(icon);
        setContentDescription(context.getString(label));
        setTooltipText(getContentDescription());
        setMinimumHeight(Ui.dp(context,Ui.MIN_TOUCH_DP));
        setMinimumWidth(Ui.dp(context,Ui.MIN_TOUCH_DP));
        setFocusable(true);
        animation.setInterpolator(new DecelerateInterpolator(1.35f));
        animation.addUpdateListener(a->{
            fold=(float)a.getAnimatedValue();
            invalidate();
        });
        setReduced(Ui.motionReduced());
    }

    void setReduced(boolean value) {
        reduced=value;
        if(value) reset();
    }

    private void reset() {
        tracking=false;
        animation.cancel();
        fold=0;
        invalidate();
    }

    private void animatePress(boolean down) {
        if(reduced || !ValueAnimator.areAnimatorsEnabled() || !isShown() || !isEnabled()) {
            reset();
            return;
        }
        animation.cancel();
        if(down) {
            animation.setFloatValues(fold,1f);
            animation.setDuration(165);
        } else if(fold<.42f) {
            // Preserve a visible response for short taps without delaying the click.
            animation.setFloatValues(fold,.58f,0f);
            animation.setDuration(210);
        } else {
            animation.setFloatValues(fold,0f);
            animation.setDuration(220);
        }
        animation.start();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> { tracking=true; animatePress(true); }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                if(tracking)animatePress(false);
                tracking=false;
            }
        }
        return super.onTouchEvent(e);
    }

    @Override public void setPressed(boolean pressed) {
        boolean changed=isPressed()!=pressed;
        super.setPressed(pressed);
        if(changed && !tracking && animation!=null && !isInTouchMode())animatePress(pressed);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if(!visible && animation!=null)reset();
    }

    @Override protected void onDetachedFromWindow() {
        reset();
        super.onDetachedFromWindow();
    }

    private void icon(Canvas c) {
        c.save();
        c.scale(.25f,.25f);
        artwork.draw(c);
        c.restore();
    }

    /** Fold one part of the vector around a crease, keeping the rest stationary. */
    private void flap(Canvas c,float l,float t,float r,float b,float hinge,float angle) {
        flap(c,l,t,r,b,hinge,angle,0);
    }

    private void flap(Canvas c,float l,float t,float r,float b,float hinge,float angle,float tilt) {
        source[0]=source[6]=l;source[2]=source[4]=r;
        source[1]=source[3]=t;source[5]=source[7]=b;
        RailFold.project(source,projected,hinge,angle);
        transform.setPolyToPoly(source,0,projected,0,4);
        c.save();
        c.rotate(-tilt,16,hinge);
        c.concat(transform);
        c.clipRect(l,t,r,b);
        c.rotate(tilt,16,hinge);
        icon(c);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        if(fold<=0 || reduced) { super.onDraw(c); return; }
        float w=getWidth()-getPaddingLeft()-getPaddingRight();
        float h=getHeight()-getPaddingTop()-getPaddingBottom();
        float span=Math.min(w,h);
        if(span<=0)return;
        c.save();
        c.translate(getPaddingLeft()+(w-span)*.5f,getPaddingTop()+(h-span)*.5f);
        c.scale(span/32f,span/32f);
        artwork.setAlpha(getImageAlpha());
        if(symbol==R.drawable.ic_rail_navigation) {
            c.translate(0,-2.2f*fold);
            flap(c,-12,-12,44,22.45f,22.4f,0,23.5f);
            flap(c,-12,22.4f,44,44,22.4f,-69f*fold,23.5f);
        } else if(symbol==R.drawable.ic_rail_music) {
            c.rotate(-10*fold,14,19);
            flap(c,0,9.2f,32,32,9.25f,0);
            flap(c,0,0,32,9.25f,9.25f,59f*fold);
        } else if(symbol==R.drawable.ic_rail_phone) {
            c.rotate(-12*fold,16,16);
            c.rotate(-45,16,16);
            // With the handle upright, pivot only the earpiece and mouthpiece.
            phonePart(c,-10,8,8,48*fold);
            phonePart(c,8,24,24,0);
            phonePart(c,24,42,24,-48*fold);
        } else if(symbol==R.drawable.ic_rail_apps) {
            for(int i=0;i<4;i++) {
                float p=RailFold.phase(fold,i);
                int col=i%2,row=i/2;
                c.save();
                c.translate((col==0?-1:1)*p,(row==0?-1:1)*p);
                flap(c,col*16,row*16,col*16+16,row*16+16,row==0?14.5f:17,
                        (row==0?62:-62)*p);
                c.restore();
            }
        } else {
            c.scale(1+.07f*fold,1-.22f*fold,16,16);
            icon(c);
            shade.setColor(0x99ffffff);
            shade.setAlpha(Math.round(148*fold));
            float x=4+23*fold;
            region.set(x-2,7,x+2,10);
            c.drawOval(region,shade);
        }
        c.restore();
    }

    private void phonePart(Canvas c,float top,float bottom,float hinge,float angle) {
        source[0]=source[6]=-10;source[2]=source[4]=42;
        source[1]=source[3]=top;source[5]=source[7]=bottom;
        RailFold.project(source,projected,hinge,angle);
        transform.setPolyToPoly(source,0,projected,0,4);
        c.save();
        c.concat(transform);
        c.clipRect(-10,top,42,bottom+.05f);
        c.rotate(45,16,16);
        icon(c);
        c.restore();
    }
}
