import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.pytorch.executorch.Module;
import org.pytorch.executorch.Tensor;
import org.pytorch.executorch.EValue;

public final class ETProbe {
    static void memory(String phase) throws Exception {
        System.out.print(phase);
        for(String line:Files.readAllLines(Paths.get("/proc/self/status")))
            if(line.startsWith("VmHWM:") || line.startsWith("VmRSS:")) System.out.print(" "+line.trim());
        System.out.println();
    }

    static double cosine(float[] a,float[] b) {
        if(a.length!=b.length) throw new AssertionError("shape");
        double worst=1;
        for(int row=0;row<a.length;row+=2048) {
            double dot=0,aa=0,bb=0;
            for(int i=row;i<row+2048;i++) {
                dot+=a[i]*b[i]; aa+=a[i]*a[i]; bb+=b[i]*b[i];
            }
            worst=Math.min(worst,dot/Math.sqrt(aa*bb));
        }
        return worst;
    }

    static double relativeError(float[] output, float[] reference) {
        double worst = 0;
        for (int row = 0; row < output.length; row += 2048) {
            double error = 0, norm = 0;
            for (int i = row; i < row + 2048; i++) {
                double diff = output[i] - reference[i];
                error += diff * diff;
                norm += reference[i] * reference[i];
            }
            worst = Math.max(worst, Math.sqrt(error / norm));
        }
        return worst;
    }

    public static void main(String[] args) {
        try {
            measure(Integer.parseInt(args[0]));
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    static void measure(int rows) throws Exception {
        FloatBuffer data=ByteBuffer.wrap(Files.readAllBytes(Paths.get("vectors"+rows+".bin")))
                .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] x=new float[2048*rows], ref=new float[2048*rows], quant=new float[2048*rows];
        data.get(x).get(ref).get(quant);
        System.out.println("rows="+rows);
        memory("baseline");
        long start=System.nanoTime();
        try(Module model=Module.load(new File("ffn"+rows+".pte").getAbsolutePath(),Module.LOAD_MODE_MMAP,1)) {
            double load=(System.nanoTime()-start)/1e6;
            memory("loaded");
            EValue input=EValue.from(Tensor.fromBlob(x,new long[]{rows,2048}));
            double[] warm=new double[30];
            double first=0,match=1,vsRef=1,maxError=0;
            for(int i=0;i<=warm.length;i++){
                start=System.nanoTime();
                float[] out=model.forward(input)[0].toTensor().getDataAsFloatArray();
                double ms=(System.nanoTime()-start)/1e6;
                if(i==0){ first=ms; memory("first"); } else warm[i-1]=ms;
                match=Math.min(match,cosine(out,quant));
                maxError=Math.max(maxError,relativeError(out,quant));
                vsRef=Math.min(vsRef,cosine(out,ref));
            }
            memory("final");
            System.out.println("warm_ms="+Arrays.toString(warm));
            System.out.println("max_relative_l2="+maxError);
            Arrays.sort(warm);
            System.out.printf(Locale.ROOT,"load_ms=%.3f first_ms=%.3f p50_ms=%.3f p95_ms=%.3f vs_torchao=%.8f vs_bf16=%.8f%n",
                load,first,(warm[14]+warm[15])/2,warm[28],match,vsRef);
            if(!(maxError<0.05 && match>0.999 && vsRef>0.95)) throw new AssertionError("numerical mismatch");
        }
    }
}
