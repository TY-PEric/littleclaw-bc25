import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.util.zip.*;

/** Adds `public synchronized Throwable fillInStackTrace() { return this; }` to battlecode.common.GameActionException.
 *  The engine builds and throws one of these every time a can*() check fails (canMove, canAttack, isActionReady...)
 *  and catches it right away; filling in the stack trace is most of that cost. Game results do not depend on the
 *  stack trace; the bytecode penalty for catching is fixed at instrumentation time. Everything else in the class is
 *  left byte-for-byte as built. */
public class PatchGAE {
    public static void main(String[] a) throws Exception {
        byte[] in;
        try (ZipFile z = new ZipFile(a[0])) {
            in = z.getInputStream(z.getEntry("battlecode/common/GameActionException.class")).readAllBytes();
        }
        ClassNode cn = new ClassNode();
        new ClassReader(in).accept(cn, 0);
        for (MethodNode m : cn.methods)
            if (m.name.equals("fillInStackTrace")) throw new IllegalStateException("already has fillInStackTrace");
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNCHRONIZED, "fillInStackTrace", "()Ljava/lang/Throwable;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1; m.maxLocals = 1;
        cn.methods.add(m);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        File out = new File(a[1], "battlecode/common/GameActionException.class");
        out.getParentFile().mkdirs();
        try (FileOutputStream f = new FileOutputStream(out)) { f.write(cw.toByteArray()); }
        System.out.println("added fillInStackTrace -> " + out);
    }
}
