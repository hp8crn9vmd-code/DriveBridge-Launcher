package com.drivebridge.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import com.drivebridge.launcher.core.BoardMotion;

/** Finite press animation with two hinged faces. Focus and ripple retain the full button area. */
final class RailButton extends ImageButton {
    private ValueAnimator animator;
    private float fold;
    private boolean down;

    RailButton(Context context,int image,int description) {
        super(context);
        setImageResource(image);
        setContentDescription(context.getString(description));
        setTooltipText(getContentDescription());
        setMinimumHeight(Ui.dp(context,Ui.MIN_TOUCH_DP));
        setMinimumWidth(Ui.dp(context,Ui.MIN_TOUCH_DP));
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        boolean pressed=isPressed() && isEnabled();
        if(pressed==down)return;
        down=pressed;
        if(!isShown() || !Ui.motionAllowed()) { resetMotion(); return; }
        if(animator==null) {
            animator=new ValueAnimator();
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a->{
                fold=(float)a.getAnimatedValue();
                invalidate();
            });
        }
        animator.cancel();
        animator.setFloatValues(fold,pressed?1f:0f);
        animator.setDuration(pressed?BoardMotion.FOLD_MS:BoardMotion.UNFOLD_MS);
        animator.start();
    }

    void resetMotion() {
        if(animator!=null)animator.cancel();
        down=false;
        fold=0;
        invalidate();
    }

    @Override protected void onVisibilityChanged(View view,int visibility) {
        super.onVisibilityChanged(view,visibility);
        if(visibility!=VISIBLE)resetMotion();
    }

    @Override protected void onDetachedFromWindow() {
        resetMotion();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        if(fold<=0f || !Ui.motionAllowed()) { super.onDraw(canvas); return; }
        float size=Math.min(getWidth()-getPaddingLeft()-getPaddingRight(),
                getHeight()-getPaddingTop()-getPaddingBottom());
        float center=(getWidth()+getPaddingLeft()-getPaddingRight())*.5f;
        for(int side=-1;side<=1;side+=2) {
            int mark=canvas.save();
            canvas.translate(center,size*BoardMotion.lift(fold));
            canvas.scale(BoardMotion.faceWidth(fold),1f);
            canvas.skew(0,side*BoardMotion.faceSlope(fold));
            canvas.translate(-center,0);
            canvas.clipRect(side<0?0:center,0,side<0?center:getWidth(),getHeight());
            super.onDraw(canvas);
            canvas.restoreToCount(mark);
        }
    }
}
