package com.example;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * بخش گرافیکی My Mod - شناسایی خودکار تمام مادهای ساخته‌شده و نمایش تنظیمات آن‌ها بدون نیاز به تغییر کد
 */
@Environment(EnvType.CLIENT)
public class ExampleModClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            // افزودن دکمه «My Mod...» در منوی تنظیمات (Options) و منوی توقف (ESC)
            if (screen instanceof OptionsScreen || screen instanceof PauseScreen) {
                Screens.getWidgets(screen).add(
                        Button.builder(Component.literal("My Mod..."), button ->
                                client.gui.setScreen(new MyModScreen(screen))
                        ).bounds(scaledWidth - 96, 6, 90, 20).build()
                );
            }
        });
    }

    /**
     * مدل اطلاعات هر ماد کشف‌شده به‌صورت خودکار
     */
    private static class DiscoveredMod {
        final String id;
        final String name;
        final String description;
        boolean enabled;
        String extraKey;       // کلید تنظیمات عددی اضافه (مثل speed یا range) در صورت وجود
        String extraLabel;     // برچسب فارسی دکمه تنظیم اضافه
        int extraValue;        // مقدار فعلی تنظیم اضافه
        int[] extraSteps;      // مقادیر قابل انتخاب با هر کلیک

        DiscoveredMod(String id, String name, String description) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.enabled = true;
        }
    }

    /**
     * صفحه کاملاً پویا و خودکار «My Mod» با پشتیبانی از صفحه‌بندی نامحدود برای مادهای آینده
     */
    private static class MyModScreen extends Screen {
        private final Screen lastScreen;
        private List<DiscoveredMod> discoveredMods = new ArrayList<>();
        private int currentPage = 0;
        private Component statusText = Component.empty();

        MyModScreen(Screen lastScreen) {
            super(Component.literal("My Mod"));
            this.lastScreen = lastScreen;
            reloadModsAndConfigs();
        }

        /**
         * اسکن خودکار تمام مادهای نصب‌شده و تشخیص مادهای ساخته‌شده توسط خودت
         */
        private void reloadModsAndConfigs() {
            List<DiscoveredMod> list = new ArrayList<>();

            for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
                ModMetadata meta = container.getMetadata();
                String id = meta.getId();

                // نادیده گرفتن خود My Mod و ماژول‌های سیستمی ماینکرفت و فابریک
                if (id.equals("mymod") || id.equals("minecraft") || id.equals("java")
                        || id.equals("fabricloader") || id.equals("fabric-api")
                        || id.startsWith("fabric-") || id.equals("mixinextras")) {
                    continue;
                }

                // تشخیص خودکار مادهای تو از ۳ طریق:
                // ۱. نویسنده ماد "Me!" یا "yahya" باشد (پیش‌فرض تمام مادهایی که می‌سازیم)
                boolean isMyAuthor = meta.getAuthors().stream().anyMatch(person -> {
                    String authorName = person.getName().toLowerCase(Locale.ROOT);
                    return authorName.equals("me!") || authorName.contains("yahya");
                });

                // ۲. داشتن تگ "mymod": true در بخش custom فایل fabric.mod.json
                boolean hasCustomFlag = false;
                if (meta.containsCustomValue("mymod")) {
                    CustomValue val = meta.getCustomValue("mymod");
                    if (val.getType() == CustomValue.CvType.BOOLEAN) {
                        hasCustomFlag = val.getAsBoolean();
                    }
                }

                // ۳. داشتن فایل تنظیمات همنام در پوشه config/<modid>.properties
                Path configFile = FabricLoader.getInstance().getConfigDir().resolve(id + ".properties");
                boolean hasConfigFile = Files.exists(configFile);

                if (isMyAuthor || hasCustomFlag || hasConfigFile) {
                    DiscoveredMod mod = new DiscoveredMod(id, meta.getName(), meta.getDescription());
                    loadModProperties(mod, configFile);
                    list.add(mod);
                }
            }

            // مرتب‌سازی حروفی بر اساس نام ماد
            list.sort(Comparator.comparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));
            this.discoveredMods = list;
        }

        /**
         * خواندن وضعیت روشن/خاموش و تنظیمات عددی اضافه از فایل config/<modid>.properties
         */
        private static void loadModProperties(DiscoveredMod mod, Path configFile) {
            Properties props = new Properties();
            if (Files.exists(configFile)) {
                try (InputStream in = Files.newInputStream(configFile)) {
                    props.load(in);
                } catch (Exception ignored) {
                }
            }

            mod.enabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));

            // جستجوی خودکار برای هر تنظیم عددی اضافه (مثل speed در FastSmelt یا range در مادهای آینده)
            List<String> keys = new ArrayList<>(props.stringPropertyNames());
            keys.sort(String::compareTo);

            for (String key : keys) {
                if (key.equals("enabled") || key.contains(".")) {
                    continue;
                }
                String rawVal = props.getProperty(key);
                if (rawVal == null) {
                    continue;
                }
                try {
                    int parsedVal = Integer.parseInt(rawVal.trim());
                    mod.extraKey = key;
                    mod.extraValue = parsedVal;
                    mod.extraLabel = resolveExtraLabel(key, props.getProperty(key + ".label"));
                    mod.extraSteps = resolveExtraSteps(key, props.getProperty(key + ".steps"), parsedVal);
                    break;
                } catch (NumberFormatException ignored) {
                }
            }
        }

        private static String resolveExtraLabel(String key, String customLabel) {
            if (customLabel != null && !customLabel.isBlank()) {
                return customLabel.trim();
            }
            return switch (key.toLowerCase(Locale.ROOT)) {
                case "speed" -> "سرعت پخت";
                case "multiplier" -> "ضریب";
                case "range", "radius" -> "محدوده";
                case "limit", "max" -> "حداکثر";
                default -> key;
            };
        }

        private static int[] resolveExtraSteps(String key, String customSteps, int currentVal) {
            if (customSteps != null && !customSteps.isBlank()) {
                String[] parts = customSteps.split(",");
                List<Integer> parsed = new ArrayList<>();
                for (String p : parts) {
                    try {
                        parsed.add(Integer.parseInt(p.trim()));
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (!parsed.isEmpty()) {
                    return parsed.stream().mapToInt(Integer::intValue).toArray();
                }
            }

            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.equals("speed") || lower.equals("multiplier")) {
                return new int[]{2, 5, 10, 15, 20};
            }
            if (currentVal > 20) {
                return new int[]{10, 25, 50, 100, 200};
            }
            return new int[]{1, 2, 3, 5, 10, 20};
        }

        @Override
        protected void init() {
            int centerX = this.width / 2;
            int leftX = centerX - 155;
            int rightBtnX = centerX + 55;
            int btnWidth = 100;

            int totalMods = this.discoveredMods.size();
            int rowHeight = 46;
            int startY = 32;
            int availableHeight = Math.max(rowHeight, this.height - 82);
            int itemsPerPage = Math.max(1, availableHeight / rowHeight);
            int totalPages = Math.max(1, (int) Math.ceil((double) totalMods / itemsPerPage));

            if (this.currentPage >= totalPages) {
                this.currentPage = totalPages - 1;
            }
            if (this.currentPage < 0) {
                this.currentPage = 0;
            }

            // عنوان بالای صفحه همراه با تعداد مادهای شناسایی‌شده
            String headerText = totalPages > 1
                    ? "My Mod - مادهای من (" + totalMods + " ماد | صفحه " + (this.currentPage + 1) + " از " + totalPages + ")"
                    : "My Mod - مادهای من (" + totalMods + " ماد)";
            StringWidget header = new StringWidget(
                    Component.literal(headerText).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    this.font
            );
            header.setPosition(centerX - header.getWidth() / 2, 10);
            this.addRenderableWidget(header);

            if (totalMods == 0) {
                StringWidget emptyMsg = new StringWidget(
                        Component.literal("هنوز هیچ مادی در پوشه mods پیدا نشد.").withStyle(ChatFormatting.GRAY),
                        this.font
                );
                emptyMsg.setPosition(centerX - emptyMsg.getWidth() / 2, this.height / 2 - 10);
                this.addRenderableWidget(emptyMsg);
            } else {
                int startIndex = this.currentPage * itemsPerPage;
                int endIndex = Math.min(startIndex + itemsPerPage, totalMods);

                for (int i = startIndex; i < endIndex; i++) {
                    DiscoveredMod mod = this.discoveredMods.get(i);
                    int rowY = startY + (i - startIndex) * rowHeight;
                    int displayNum = i + 1;

                    // نام ماد
                    StringWidget titleWidget = new StringWidget(
                            Component.literal(displayNum + ". " + mod.name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                            this.font
                    );
                    titleWidget.setPosition(leftX, rowY + 2);
                    this.addRenderableWidget(titleWidget);

                    // توضیحات کوتاه ماد (از فایل fabric.mod.json)
                    String shortDesc = trimDescription(mod.description, 36);
                    StringWidget descWidget = new StringWidget(
                            Component.literal(shortDesc).withStyle(ChatFormatting.GRAY),
                            this.font
                    );
                    descWidget.setPosition(leftX, rowY + 15);
                    this.addRenderableWidget(descWidget);

                    // دکمه روشن / خاموش (برای تمام مادها به‌صورت خودکار)
                    Button toggleBtn = Button.builder(
                            formatStateLabel(mod.enabled),
                            btn -> {
                                mod.enabled = !mod.enabled;
                                saveModProperty(mod.id, "enabled", Boolean.toString(mod.enabled));
                                sendInGameCommand(mod.id + (mod.enabled ? " on" : " off"));
                                this.statusText = Component.literal("✔ " + mod.name + (mod.enabled ? " روشن شد." : " خاموش شد."))
                                        .withStyle(mod.enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
                                rebuildScreen();
                            }
                    ).bounds(rightBtnX, rowY, btnWidth, 20).build();
                    this.addRenderableWidget(toggleBtn);

                    // اگر ماد تنظیم عددی اضافه داشت (مثل سرعت کوره)، دکمه آن هم خودکار ساخته می‌شود
                    if (mod.extraKey != null) {
                        String suffix = (mod.extraKey.equalsIgnoreCase("speed") || mod.extraKey.equalsIgnoreCase("multiplier")) ? "x" : "";
                        Button extraBtn = Button.builder(
                                Component.literal(mod.extraLabel + ": " + mod.extraValue + suffix).withStyle(ChatFormatting.GOLD),
                                btn -> {
                                    mod.extraValue = getNextStep(mod.extraSteps, mod.extraValue);
                                    mod.enabled = true;
                                    saveModProperty(mod.id, "enabled", "true");
                                    saveModProperty(mod.id, mod.extraKey, Integer.toString(mod.extraValue));
                                    sendInGameCommand(mod.id + " " + mod.extraKey + " " + mod.extraValue);
                                    this.statusText = Component.literal("✔ " + mod.extraLabel + " (" + mod.name + ") روی " + mod.extraValue + suffix + " تنظیم شد.")
                                            .withStyle(ChatFormatting.GOLD);
                                    rebuildScreen();
                                }
                        ).bounds(rightBtnX, rowY + 21, btnWidth, 18).build();
                        this.addRenderableWidget(extraBtn);
                    }
                }
            }

            // نمایش پیام وضعیت آخرین تغییر
            if (!this.statusText.getString().isEmpty()) {
                StringWidget statusWidget = new StringWidget(this.statusText, this.font);
                statusWidget.setPosition(centerX - statusWidget.getWidth() / 2, this.height - 44);
                this.addRenderableWidget(statusWidget);
            }

            // نوار دکمه‌های پایین صفحه (صفحه قبل / بازگشت / صفحه بعد)
            if (totalPages > 1) {
                Button prevBtn = Button.builder(Component.literal("◀ قبلی"), btn -> {
                    this.currentPage--;
                    rebuildScreen();
                }).bounds(centerX - 155, this.height - 26, 70, 20).build();
                prevBtn.active = (this.currentPage > 0);
                this.addRenderableWidget(prevBtn);

                this.addRenderableWidget(
                        Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                                .bounds(centerX - 80, this.height - 26, 160, 20)
                                .build()
                );

                Button nextBtn = Button.builder(Component.literal("بعدی ▶"), btn -> {
                    this.currentPage++;
                    rebuildScreen();
                }).bounds(centerX + 85, this.height - 26, 70, 20).build();
                nextBtn.active = (this.currentPage < totalPages - 1);
                this.addRenderableWidget(nextBtn);
            } else {
                this.addRenderableWidget(
                        Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                                .bounds(centerX - 100, this.height - 26, 200, 20)
                                .build()
                );
            }
        }

        private void rebuildScreen() {
            this.clearWidgets();
            this.init();
        }

        private static String trimDescription(String desc, int maxChars) {
            if (desc == null || desc.isBlank()) {
                return "ماد سفارشی فعال در بازی";
            }
            String singleLine = desc.replace('\n', ' ').trim();
            if (singleLine.length() <= maxChars) {
                return singleLine;
            }
            return singleLine.substring(0, maxChars - 3) + "...";
        }

        private static Component formatStateLabel(boolean enabled) {
            return enabled
                    ? Component.literal("وضعیت: روشن").withStyle(ChatFormatting.GREEN)
                    : Component.literal("وضعیت: خاموش").withStyle(ChatFormatting.RED);
        }

        private static int getNextStep(int[] steps, int current) {
            for (int i = 0; i < steps.length; i++) {
                if (steps[i] == current) {
                    return steps[(i + 1) % steps.length];
                }
            }
            return steps.length > 0 ? steps[0] : current + 1;
        }

        private void sendInGameCommand(String commandWithoutSlash) {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.connection.sendCommand(commandWithoutSlash);
            }
        }

        private static void saveModProperty(String modId, String key, String value) {
            try {
                Path path = FabricLoader.getInstance().getConfigDir().resolve(modId + ".properties");
                Files.createDirectories(path.getParent());
                Properties props = new Properties();
                if (Files.exists(path)) {
                    try (InputStream in = Files.newInputStream(path)) {
                        props.load(in);
                    }
                }
                props.setProperty(key, value);
                try (OutputStream out = Files.newOutputStream(path)) {
                    props.store(out, "Managed by My Mod");
                }
            } catch (Exception ignored) {
            }
        }

        @Override
        public void onClose() {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(this.lastScreen);
            }
        }
    }
}
