package com.xiuming.xoptionsguard.mixin;

import com.xiuming.xoptionsguard.ClientGuard;
import com.xiuming.xoptionsguard.Guard;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import java.io.File;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Options.class)
public abstract class OptionsMixin {

    @Unique
    private Double xoptionsguard$originalGamma;

    @Shadow
    private File optionsFile;

    @Inject(method = "save", at = @At("HEAD"), remap = false)
    private void xoptionsguard$beforeSave(CallbackInfo ci) {
        Options self = (Options) (Object) this;
        try {
            Guard.initFromOptionsFile(optionsFile == null ? null : optionsFile.toPath());
            Guard.ensureInitialized();
            ClientGuard.beforeSave(self);
            Double gamma = self.gamma().get();
            if (gamma != null && (gamma < 0.0D || gamma > 1.0D)) {
                xoptionsguard$originalGamma = gamma;
                self.gamma().set(Guard.clamp(gamma));
            }
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] beforeSave failed: {}", t.toString());
        }
    }

    @Inject(method = "save", at = @At("RETURN"), remap = false)
    private void xoptionsguard$afterSave(CallbackInfo ci) {
        Options self = (Options) (Object) this;
        try {
            Guard.initFromOptionsFile(optionsFile == null ? null : optionsFile.toPath());
            Guard.ensureInitialized();
            if (xoptionsguard$originalGamma != null) {
                self.gamma().set(xoptionsguard$originalGamma);
                xoptionsguard$originalGamma = null;
            }
            Guard.afterSave();
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] afterSave failed: {}", t.toString());
        }
    }

    @Inject(method = "updateResourcePacks", at = @At("RETURN"), remap = false, require = 0)
    private void xoptionsguard$afterUpdateResourcePacks(PackRepository repository, CallbackInfo ci) {
        try {
            ClientGuard.onUserPackSelection((Options) (Object) this);
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] onUserPackSelection failed: {}", t.toString());
        }
    }
}
