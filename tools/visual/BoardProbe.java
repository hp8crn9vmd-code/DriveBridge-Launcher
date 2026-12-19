import com.drivebridge.launcher.core.BoardColors;
import com.drivebridge.launcher.core.BoardGeometry;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;

/** Emit the two uncomposited ARGB layers using the same pixel grids as DriveArt. */
public final class BoardProbe {
    public static void main(String[] args) throws Exception {
        for (int[] size : new int[][]{{710,319},{703,395},{1280,720},{900,1400}}) {
            System.err.println(size[0]+"x"+size[1]+" "+BoardGeometry.at(size[0],size[1]));
        }
        try(var out=new DataOutputStream(new BufferedOutputStream(System.out))) {
            for(int y=0;y<72;y++)for(int x=0;x<128;x++)
                out.writeInt(BoardColors.background(x/128f,y/72f));
            for(int y=0;y<261;y++)for(int x=0;x<324;x++)
                out.writeInt(BoardColors.voice(x,y));
        }
    }
}
