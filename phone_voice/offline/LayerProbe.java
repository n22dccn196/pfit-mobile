import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.Locale;

public final class LayerProbe {
    private static float[] vector(ByteBuffer data) {
        float[] v = new float[2048];
        for (int i=0; i<v.length; i++) v[i] = data.getFloat();
        return v;
    }

    private static float[] project(ByteBuffer data, float[] v, int rows, int bits) {
        float[] y = new float[rows];
        int scales = data.position();
        if (bits != 16) data.position(scales + rows*v.length/64*4);
        for (int r=0; r<rows; r++) {
            float sum = 0;
            for (int start=0; start<v.length; start+=64) {
                if (bits == 16) {
                    for (int j=start; j<start+64; j++)
                        sum += v[j]*Float.intBitsToFloat(data.getShort()<<16);
                    continue;
                }
                float partial = 0;
                for (int j=start; j<start+64;) {
                    int b = data.get();
                    if (bits == 8) partial += v[j++]*b;
                    else {
                        partial += v[j++]*((b<<28)>>28);
                        partial += v[j++]*(b>>4);
                    }
                }
                sum += partial*data.getFloat(scales);
                scales += 4;
            }
            y[r] = sum;
        }
        return y;
    }

    private static double cosine(float[] a, float[] b) {
        double dot=0, aa=0, bb=0;
        for (int i=0;i<a.length;i++) {
            dot+=a[i]*b[i]; aa+=a[i]*a[i]; bb+=b[i]*b[i];
        }
        return dot/Math.sqrt(aa*bb);
    }

    public static void main(String[] args) throws Exception {
        for (int bits : new int[]{16,8,4}) {
            try (RandomAccessFile f = new RandomAccessFile("ffn"+bits+".bin","r")) {
                ByteBuffer data=f.getChannel().map(FileChannel.MapMode.READ_ONLY,0,f.length())
                        .order(ByteOrder.LITTLE_ENDIAN);
                float[] x=vector(data), reference=vector(data);
                long t=System.nanoTime();
                float[] a=project(data,x,7680,bits), b=project(data,x,7680,bits);
                for(int j=0;j<a.length;j++) a[j]=(float)(a[j]/(1+Math.exp(-a[j]))*b[j]);
                float[] out=project(data,a,2048,bits);
                double ms=(System.nanoTime()-t)/1e6;
                double match=cosine(out,vector(data));
                if (!(match>0.99999) || data.hasRemaining()) throw new AssertionError(match);
                System.out.printf(Locale.ROOT,"bits=%d bytes=%d ms=%.1f python=%.7f bf16=%.6f%n",
                        bits,f.length(),ms,match,cosine(out,reference));
            }
        }
    }
}
