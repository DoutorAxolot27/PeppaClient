package peppa.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import peppa.mod.hud.HudEditorScreen;

/**
 * Só para testar o mod sem ninguém jogando: liga com -Dpeppa.devWorld=1 (nunca em uso normal).
 * Cria um mundo de teste, veste armadura, toma uma poção, tira um print do HUD e outro do editor,
 * e escreve "[Peppa] teste ok" no log.
 */
final class DevTest {
    private int ticks;
    private boolean started;

    static boolean enabled() {
        return System.getProperty("peppa.devWorld") != null;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!started && mc.currentScreen instanceof GuiMainMenu) {
            started = true;
            WorldSettings s = new WorldSettings(1234L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            mc.launchIntegratedServer("PeppaTeste", "PeppaTeste", s);
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) return;
        ticks++;
        if (ticks == 40) {
            ItemStack[] a = mc.thePlayer.inventory.armorInventory;
            a[3] = new ItemStack(Items.diamond_helmet);
            a[2] = new ItemStack(Items.diamond_chestplate);
            a[1] = new ItemStack(Items.iron_leggings);
            a[0] = new ItemStack(Items.diamond_boots);
            a[0].setItemDamage(300);
            mc.thePlayer.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 20 * 90, 1));
            mc.thePlayer.addPotionEffect(new PotionEffect(Potion.damageBoost.id, 20 * 45, 0));
        }
        if (ticks == 120) shot(mc, "peppa-hud.png");
        if (ticks == 130) mc.displayGuiScreen(new HudEditorScreen(PeppaMod.hud));
        if (ticks == 170) {
            shot(mc, "peppa-editor.png");
            System.out.println("[Peppa] teste ok");
        }
    }

    private static void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        System.out.println("[Peppa] print salvo: " + name);
    }
}
