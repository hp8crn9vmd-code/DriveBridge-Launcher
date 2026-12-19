package com.drivebridge.launcher.voice;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import com.drivebridge.launcher.ui.Ui;

/** Reflow in place without recreating the focused button or moving an active view between parents. */
final class VoiceActions extends LinearLayout {
    final LinearLayout review, tools;
    private final int margin;

    VoiceActions(Context context) {
        super(context);
        margin=Ui.dp(context,3);
        review=new LinearLayout(context);
        tools=new LinearLayout(context);
        addView(review);
        addView(tools);
    }

    private int cell(LinearLayout group) {
        int width=Ui.dp(getContext(),48);
        for(int i=0;i<group.getChildCount();i++) {
            Button b=(Button)group.getChildAt(i);
            int label=(int)Math.ceil(b.getPaint().measureText(b.getText().toString()));
            width=Math.max(width,label+b.getCompoundPaddingLeft()+b.getCompoundPaddingRight());
        }
        return width+2*margin;
    }

    private void reflow(LinearLayout group,boolean stack,int width) {
        group.setOrientation(stack?VERTICAL:HORIZONTAL);
        LayoutParams bounds=(LayoutParams)group.getLayoutParams();
        bounds.width=width;
        bounds.height=LayoutParams.WRAP_CONTENT;
        bounds.weight=width==0?1:0;
        for(int i=0;i<group.getChildCount();i++) {
            View child=group.getChildAt(i);
            LayoutParams item=(LayoutParams)child.getLayoutParams();
            item.width=stack?LayoutParams.MATCH_PARENT:0;
            item.weight=stack?0:1;
            item.height=LayoutParams.WRAP_CONTENT;
            item.setMargins(margin,margin,margin,margin);
        }
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int toolsWidth=cell(tools);
        var plan=VoiceLayout.rows(MeasureSpec.getSize(widthSpec),cell(review),toolsWidth);
        setOrientation(plan.oneRow()?HORIZONTAL:VERTICAL);
        reflow(review,plan.stackReview(),plan.oneRow()?0:LayoutParams.MATCH_PARENT);
        reflow(tools,plan.stackTools(),plan.oneRow()?3*toolsWidth:LayoutParams.MATCH_PARENT);
        super.onMeasure(widthSpec,heightSpec);
    }
}
