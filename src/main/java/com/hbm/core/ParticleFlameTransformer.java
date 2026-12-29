package com.hbm.core;

import static com.hbm.core.HbmCorePlugin.coreLogger;
import static org.objectweb.asm.Opcodes.IRETURN;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Makes vanilla flame particles fullbright. The shotgun muzzle flash in FirstPersonGunHandler
 * renders with lightmap (240, 240); vanilla ParticleFlame otherwise samples world lighting and
 * appears dark in unlit areas even though it is fire.
 */
final class ParticleFlameTransformer {

	static final String TARGET = "net.minecraft.client.particle.ParticleFlame";
	private static final int FULLBRIGHT_LIGHTMAP = 0xF000F0;

	private ParticleFlameTransformer() {
	}

	static byte[] transform(String name, String transformedName, byte[] basicClass) {
		try {
			ClassReader cr = new ClassReader(basicClass);
			ClassNode cn = new ClassNode();
			cr.accept(cn, 0);

			boolean patched = false;
			for (MethodNode mn : cn.methods) {
				if(("getBrightnessForRender".equals(mn.name) || "func_189214_a".equals(mn.name)) && "(F)I".equals(mn.desc)) {
					InsnList body = new InsnList();
					body.add(new LdcInsnNode(Integer.valueOf(FULLBRIGHT_LIGHTMAP)));
					body.add(new InsnNode(IRETURN));
					AsmHelper.clearAndSetInstructions(mn, body);
					patched = true;
					break;
				}
			}

			if(!patched) {
				coreLogger.warn("ParticleFlame.getBrightnessForRender not found, flame particles will keep vanilla lighting");
				return basicClass;
			}

			ClassWriter cw = new MinecraftClassWriter(cr, ClassWriter.COMPUTE_FRAMES);
			cn.accept(cw);
			return cw.toByteArray();
		} catch(Throwable t) {
			coreLogger.warn("Failed to patch ParticleFlame lighting", t);
			return basicClass;
		}
	}
}
