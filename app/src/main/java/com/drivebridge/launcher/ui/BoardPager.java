package com.drivebridge.launcher.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import com.drivebridge.launcher.core.BoardMotion;
import java.util.function.IntConsumer;

/** Only the dashboard content slides. The rail and status controls stay in their original bounds. */
final class BoardPager extends FrameLayout {
    private final BoardMotion motion=new BoardMotion();
    private final Rect bounds=new Rect();
    private final IntConsumer selected;
    private final int slop,threshold;
    private View provider;
    private int page;
    private float position;
    private ValueAnimator animation;
    private boolean dragging;

    BoardPager(Context context,IntConsumer selected) {
        super(context);
        this.selected=selected;
        slop=Math.max(Ui.dp(context,12),ViewConfiguration.get(context).getScaledTouchSlop());
        threshold=Math.max(Ui.dp(context,48),slop);
    }

    void setProvider(View widget) { provider=widget; }

    private void beginGesture(MotionEvent event) {
        bounds.setEmpty();
        if(provider!=null && page==0 && provider.isShown()) {
            provider.getDrawingRect(bounds);
            offsetDescendantRectToMyCoords(provider,bounds);
        }
        if(!motion.beginOnCard(event.getX(),event.getY(),slop,
                bounds.left,bounds.top,bounds.right,bounds.bottom)) {
            // Neither this pager nor the outer HomePage scroll view may steal a map pan or pinch.
            requestDisallowInterceptTouchEvent(true);
        }
    }

    void select(int index) {
        if(index<0 || index>=getChildCount())return;
        stopAnimation();
        motion.cancel();
        dragging=false;
        page=index;
        selected.accept(page);
        float distance=Math.abs(position-page);
        if(!Ui.motionAllowed() || !isShown() || getWidth()==0 || distance<.001f || distance>1f) {
            render(page);
            return;
        }
        ValueAnimator next=ValueAnimator.ofFloat(position,page);
        animation=next;
        next.setInterpolator(new DecelerateInterpolator());
        next.setDuration(Math.max(75,Math.round(BoardMotion.SETTLE_MS*distance)));
        next.addUpdateListener(a->render((float)a.getAnimatedValue()));
        next.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if(animation!=a)return;
                animation=null;
                render(page);
            }
        });
        next.start();
    }

    private void render(float value) {
        position=value;
        for(int i=0;i<getChildCount();i++) {
            View child=getChildAt(i);
            float delta=i-value;
            // Keep non-current pages measured so the first drag frame never shows an empty pane.
            int visibility=Math.abs(delta)<1f?VISIBLE:INVISIBLE;
            if(child.getVisibility()!=visibility)child.setVisibility(visibility);
            child.setTranslationX(visibility==VISIBLE?delta*getWidth():0);
            int priority=i==page?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
            if(child.getImportantForAccessibility()!=priority)child.setImportantForAccessibility(priority);
        }
    }

    private void stopAnimation() {
        ValueAnimator prior=animation;
        animation=null;
        if(prior!=null)prior.cancel();
    }

    void settleImmediately() {
        stopAnimation();
        dragging=false;
        motion.cancel();
        render(page);
    }

    private boolean drag(MotionEvent event) {
        if(!motion.move(event.getX(),event.getY()))return false;
        if(!dragging)requestDisallowInterceptTouchEvent(true);
        dragging=true;
        if(Ui.motionAllowed())render(motion.position(page,event.getX(),getWidth()));
        return true;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
            boolean wasMoving=animation!=null;
            settleImmediately();
            // A settling page can have a different control under the same finger after snapping.
            if(wasMoving)return true;
            beginGesture(event);
        } else if(event.getPointerCount()!=1 || event.getActionMasked()==MotionEvent.ACTION_CANCEL) {
            motion.cancel();
        } else if(event.getActionMasked()==MotionEvent.ACTION_MOVE) {
            return drag(event);
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if(event.getPointerCount()!=1 || action==MotionEvent.ACTION_CANCEL) {
            settleImmediately();
        } else if(action==MotionEvent.ACTION_MOVE) {
            drag(event);
        } else if(action==MotionEvent.ACTION_UP) {
            if(dragging)select(motion.finish(page,event.getX(),event.getY(),threshold));
            else motion.cancel();
        }
        return true;
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        settleImmediately();
    }

    @Override protected void onVisibilityChanged(View view,int visibility) {
        super.onVisibilityChanged(view,visibility);
        if(visibility!=VISIBLE && motion!=null)settleImmediately();
    }

    @Override protected void onDetachedFromWindow() {
        settleImmediately();
        super.onDetachedFromWindow();
    }
}
