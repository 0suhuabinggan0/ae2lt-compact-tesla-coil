package com.moakiee.ae2lt.compact.mixin;

import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.common.ingredients.DecoratingIngredientRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mezz.jei.api.ingredients.IIngredientRenderer;

/**
 * AE2LT's JEI renderer already draws large stack counts. JEI 19.76 also
 * applies its built-in item decorator (which draws the stack count again),
 * so skip only JEI's extra decoration for that renderer.
 */
@Mixin(value = DecoratingIngredientRenderer.class, remap = false)
public abstract class JeiDecoratingIngredientRendererMixin<T> {
    @Final
    @Shadow
    private IIngredientRenderer<T> delegate;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/Object;IILmezz/jei/api/ingredients/rendering/IIngredientRenderContext;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lmezz/jei/api/ingredients/rendering/IIngredientRenderContext;renderDecorations()Z"
            ),
            cancellable = true,
            remap = false
    )
    private void compactTeslaCoil$skipDuplicateCount(
            GuiGraphics graphics,
            Object ingredient,
            int x,
            int y,
            IIngredientRenderContext context,
            CallbackInfo ci
    ) {
        if (delegate != null
                && "com.moakiee.ae2lt.integration.jei.LargeStackJeiItemRenderer"
                .equals(delegate.getClass().getName())) {
            ci.cancel();
        }
    }
}
