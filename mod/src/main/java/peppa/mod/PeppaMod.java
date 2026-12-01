package peppa.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import peppa.mod.hud.HudConfig;
import peppa.mod.hud.HudEditorScreen;
import peppa.mod.hud.HudManager;

import java.io.File;

/**
 * Mod do Peppa Client para a 1.8.9: HUD com FPS, CPS, ping, coordenadas, armadura, poções e keystrokes,
 * nas cores do launcher. Shift direito abre o editor para arrastar e ligar/desligar cada item.
 * Só mostra informação (nada que dê vantagem), dentro das regras do Hypixel.
 */
@Mod(modid = PeppaMod.MODID, name = "Peppa Client", version = PeppaMod.VERSION, clientSideOnly = true,
        acceptedMinecraftVersions = "[1.8.9]")
public class PeppaMod {
    public static final String MODID = "peppamod";
    public static final String VERSION = "0.1.0";

    public static HudManager hud;
    private static KeyBinding editorKey;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File cfg = new File(event.getModConfigurationDirectory(), "peppa-hud.json");
        hud = new HudManager(new HudConfig(cfg));
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        editorKey = new KeyBinding("Editar HUD do Peppa", Keyboard.KEY_RSHIFT, "Peppa Client");
        ClientRegistry.registerKeyBinding(editorKey);
        MinecraftForge.EVENT_BUS.register(hud);
        MinecraftForge.EVENT_BUS.register(this);
        if (DevTest.enabled()) MinecraftForge.EVENT_BUS.register(new DevTest());
        System.out.println("[Peppa] mod " + VERSION + " carregado");
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (editorKey.isPressed() && mc.currentScreen == null && mc.theWorld != null) {
            mc.displayGuiScreen(new HudEditorScreen(hud));
        }
    }
}
