package com.drivebridge.launcher.core;

/** Piecewise color ramps in the reference card's own coordinate system. */
public final class BoardColors {
    private BoardColors() {}
    public static final int PROMPT_TINT=0x92032a50;

    private static int mix(int a,int b,float t) {
        if(t<=0)return a;
        if(t>=1)return b;
        int r=(a>>16)&255,g=(a>>8)&255,blue=a&255;
        return ((r+Math.round((((b>>16)&255)-r)*t))<<16)
                | ((g+Math.round((((b>>8)&255)-g)*t))<<8)
                | (blue+Math.round(((b&255)-blue)*t));
    }

    private static int ramp(float x,int[] stops,int[] colors) {
        int i=1;
        while(i<stops.length-1 && x>stops[i])i++;
        return mix(colors[i-1],colors[i],(x-stops[i-1])/(stops[i]-stops[i-1]));
    }

    private static final int[] X={0,29,69,104,129,166,199,239,285,323};
    private static final int[] SKY={0x00447d,0x004680,0x00558c,0x00689b,0x0074a4,0x017fad,0x0187b2,0x0093b9,0x019fc0,0x00aac3};
    private static final int[] MIDDLE={0x00437c,0x00457d,0x005389,0x006597,0x0075a3,0x0188af,0x009ab8,0x01aac1,0x00aec1,0x02aebd};
    private static final int[] HORIZON={0x003f7c,0x00417d,0x004884,0x015c94,0x0077a5,0x03a2be,0x00b6c9,0x00b5c6,0x00afbf,0x02aebf};
    private static final int[] FOLD={0,55,90,110,119,125,129,134,141,156,181,204,239,259,279,299,323};
    private static final int[] EDGE={0x0e2860,0x0c2b69,0x0e2d6c,0x0f3271,0x0a3475,0x005188,0x0181a8,0x00b8ce,0x03d0dc,0x00e3e1,0x00f5e7,0x00f6e8,0x00f6e5,0x02ebe3,0x00e2de,0x02cccf,0x00b3c1};
    private static final int[] INNER={0x0d2c6c,0x0e2c70,0x083475,0x003c7c,0x00538b,0x006697,0x0079a7,0x0082ad,0x008eb4,0x00a6bf,0x00b6c8,0x00bece,0x00bdcd,0x00b7c9,0x00b3c7,0x00b0c4,0x00afbf};
    private static final int[] DEEP={0x0b1942,0x081a46,0x071945,0x081a46,0x091c4c,0x091d4a,0x0a1f51,0x0b2458,0x081e4e,0x081e4e};

    /** Narrow diagonal highlight with a soft origin and two intersecting navy folds. */
    public static int voice(float x,float y) {
        float edge=237.7f-.383f*x;
        float d=y-edge;
        int sky=mix(ramp(x,X,SKY),ramp(x,X,MIDDLE),(y-20)/80);
        int upper=mix(sky,ramp(x,X,HORIZON),(y-100)/46);
        int inner=mix(upper,ramp(x,FOLD,INNER),(d+54)/36);
        float shine=Math.max(0,1+d/18);
        int lit=mix(inner,ramp(x,FOLD,EDGE),shine*(.7f+.3f*shine));
        int navy=ramp(x,X,DEEP);
        int ridge=mix(0x005181,0x007594,(x-130)/75);
        ridge=mix(ridge,0x00678e,(x-239)/80);
        int far=mix(0x013676,0x0e337a,(x-260)/60);
        int lower=mix(ridge,far,d/51);
        float cut=Math.min(188+.365f*(x-126),235-.425f*(x-260));
        lower=mix(lower,navy,(y-cut+1)/2);
        float softness=Math.max(2,Math.min(22,(130-x)*.19f));
        return 0xff000000|mix(lit,lower,.5f+d/softness);
    }

    // Sparse luminance stops across the visible top, gutters, and bottom.
    // Offsets are fractions of the full display, in thousandths.
    private static final int[] STOPS={0,115,275,405,510,590,650,730,810,880,1000};
    private static final int[][] LIGHT={
        {38,38,36,42,47,49,50,48,43,38,27},
        {40,40,41,46,51,54,55,53,47,41,23},
        {41,41,43,47,54,59,59,54,45,35,16},
        {41,41,44,48,52,53,51,44,33,24,8},
        {41,41,41,41,43,44,36,20,10,9,7},
        {38,38,35,26,15,11,10,8,7,6,6},
        {30,30,24,12,8,6,6,6,5,5,4}
    };
    private static final int[] ROWS={0,95,350,545,637,732,1000};

    private static float lerp(float start,float end,float p) {
        return start+(end-start)*p;
    }

    /** Interpolate the static backdrop once when the shared artwork is created. */
    public static int background(float x,float y) {
        x=1000*Math.max(0,Math.min(1,x));
        y=1000*Math.max(0,Math.min(1,y));
        int i=1,j=1;
        while(i<STOPS.length-1 && x>STOPS[i])i++;
        while(j<ROWS.length-1 && y>ROWS[j])j++;
        float u=(x-STOPS[i-1])/(STOPS[i]-STOPS[i-1]);
        float v=(y-ROWS[j-1])/(ROWS[j]-ROWS[j-1]);
        float a=lerp(LIGHT[j-1][i-1],LIGHT[j-1][i],u);
        float b=lerp(LIGHT[j][i-1],LIGHT[j][i],u);
        return 0xff000000|(Math.round(lerp(a,b,v))*0x010101);
    }
}
