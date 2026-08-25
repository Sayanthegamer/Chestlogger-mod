package com.chestlogger.mixin;

import com.chestlogger.container.ContainerContext;
import com.chestlogger.container.FabricContainerContextResolver;
import com.chestlogger.container.MenuContainerAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Inject(method = "openMenu", at = @At("RETURN"))
    private void chestlogger$onOpenMenu(MenuProvider menuProvider, CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.containerMenu instanceof MenuContainerAccessor accessor) {
            ContainerContext context = FabricContainerContextResolver.resolveContext(player, menuProvider);
            if (context != null) {
                accessor.chestlogger$setContainerContext(context);
            }
        }
    }
}
