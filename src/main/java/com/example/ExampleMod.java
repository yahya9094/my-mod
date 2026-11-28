package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * ماد My Mod - هاب مرکزی مدیریت و تنظیمات تمام مادهای ساخته‌شده (نسخه 26.3 فابریک)
 */
public class ExampleMod implements ModInitializer {

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("mymod")
                    .executes(ctx -> {
                        ctx.getSource().sendSuccess(() -> Component.literal("برای باز کردن تنظیمات مادها، کلید ESC (یا Options) را بزنید و روی دکمه «My Mod...» کلیک کنید.")
                                .withStyle(ChatFormatting.GOLD), false);
                        return 1;
                    }));
        });
    }
}
