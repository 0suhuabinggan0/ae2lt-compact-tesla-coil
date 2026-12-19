package com.moakiee.ae2lt.compact.mixin;

import java.util.List;
import java.util.Set;

import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Only enables the JEI compatibility mixin when JEI is actually installed. */
public final class CompactMixinPlugin implements IMixinConfigPlugin {
    private boolean jeiPresent;

    @Override
    public void onLoad(String mixinPackage) {
        IModFileInfo jei = LoadingModList.get().getModFileById("jei");
        jeiPresent = jei != null
                && !jei.getMods().isEmpty()
                && jei.getMods().get(0).getVersion()
                .compareTo(new DefaultArtifactVersion("19.76.0")) >= 0;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return jeiPresent;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
