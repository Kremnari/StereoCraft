package com.mitchellmarx.stereoscopic.guiprobe;

import com.mitchellmarx.stereoscopic.config.StereoConfig;
import com.mitchellmarx.stereoscopic.core.StereoMode;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * Scripted GUI probe for a real modpack instance. Dev-only, never in the shipped jar: built
 * as {@code stereoscopic-guiprobe-*.jar} and active only with
 * {@code -Dstereoscopic.guiprobe=<script>} (path absolute or relative to the game dir), or when
 * the game dir holds a one-shot {@value #TRIGGER} whose first line is the script path; the
 * probe deletes it on start, so a launcher that cannot pass JVM flags can still arm one run.
 * A second line {@code headless} (written by {@code run-probe.sh --headless}, whose wrapper ran
 * the game in a headless gamescope) makes the probe go fullscreen first, so the game takes the
 * virtual output's size instead of its remembered window size.
 *
 * <p>Script: one command per line, {@code #} comments. Commands run from client ticks:
 * <pre>
 *   world &lt;folder&gt;              load the save, creating a creative superflat if missing
 *   mode OFF|SBS_HALF|SBS_FULL    set the stereo mode (not saved to the config)
 *   hud on|off                    gameSettings.hideGUI
 *   fullscreen on|off             toggle fullscreen if it differs; undone at the end
 *   shaders on|off                Angelica/Iris shaders (saved by Iris); restored at the end
 *   cmd &lt;command&gt;                run a server command as the console (no cheats needed)
 *   look &lt;yaw&gt; &lt;pitch&gt;           set the player's view angles
 *   set &lt;field&gt; &lt;value&gt;          set a StereoConfig float/boolean field live (not saved);
 *                                 every field set is put back at the end
 *   open &lt;class&gt; [parent|player] display a GuiScreen built by reflection
 *   call &lt;class&gt; &lt;static&gt; [m...]  call a static no-arg method, then no-arg methods on its result
 *   close                         close the current screen
 *   wait &lt;ticks&gt;
 *   mouse &lt;x&gt; &lt;y&gt;               warp the cursor (window pixels, LWJGL bottom-up Y) and log
 *                                 where Mouse then reports it (whether the warp took)
 *   shot &lt;name&gt;                  screenshot to screenshots/guiprobe/&lt;run&gt;/&lt;name&gt;.png
 *   for mode A B C ... end        repeat the block per mode; ${mode} is substituted
 *   quit                          shut the game down
 * </pre>
 * A failing command is logged and skipped. Results go to {@code probe-log.txt} beside the shots.
 */
@Mod(modid = "stereoscopic_guiprobe", name = "StereoCraft GUI probe", version = "1",
    dependencies = "required-after:stereoscopic", acceptableRemoteVersions = "*")
public final class StereoGuiProbe {

    private static final Logger LOG = LogManager.getLogger("StereoGuiProbe");
    static final String TRIGGER = "stereoscopic-guiprobe.run";
    private static String script = System.getProperty("stereoscopic.guiprobe");
    private static final int BOOT_TICKS = 100;
    private static final int WORLD_TIMEOUT = 20 * 600;

    private List<String> commands;
    private int pc = 0;
    private int wait = 0;
    private int ticks = 0;
    private int worldWait = -1;
    private File outDir;
    private final StringBuilder log = new StringBuilder();
    private StereoMode originalMode;
    private boolean done;
    private static boolean headless;
    private boolean fullscreenToggled;
    private Boolean originalShaders;
    private final java.util.Map<String, Object> originalConfig = new java.util.LinkedHashMap<>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        if (script == null || script.isEmpty()) {
            final File trigger = new File(Minecraft.getMinecraft().mcDataDir, TRIGGER);
            if (!trigger.isFile()) return;
            try {
                final List<String> lines = Files.readAllLines(trigger.toPath(), StandardCharsets.UTF_8);
                script = lines.isEmpty() ? null : lines.get(0).trim();
                headless = lines.size() > 1 && lines.get(1).trim().equals("headless");
            } catch (Exception ex) {
                LOG.error("GUI probe: could not read {}", trigger, ex);
            }
            if (!trigger.delete()) LOG.warn("GUI probe: could not delete {}", trigger);
            if (script == null || script.isEmpty()) return;
        }
        FMLCommonHandler.instance().bus().register(this);
        LOG.info("GUI probe armed with script {}", script);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || done) return;
        final Minecraft mc = Minecraft.getMinecraft();
        ticks++;
        if (commands == null) {
            if (!atMainMenu(mc) || ticks < BOOT_TICKS) return;
            start(mc);
            return;
        }
        if (worldWait >= 0) {
            if (mc.theWorld != null && mc.thePlayer != null) {
                note("world ready after " + worldWait + " ticks");
                worldWait = -1;
                wait = 100; // chunks
            } else if (++worldWait > WORLD_TIMEOUT) {
                note("FAIL world did not load; stopping");
                finish(mc);
            }
            return;
        }
        if (wait > 0) { wait--; return; }
        if (pc >= commands.size()) { finish(mc); return; }
        final String line = commands.get(pc++);
        try {
            run(mc, line);
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            note("FAIL " + line + " -> " + c);
            LOG.error("GUI probe command failed: {}", line, t);
        }
    }

    private static boolean atMainMenu(Minecraft mc) {
        if (mc.theWorld != null || mc.currentScreen == null) return false;
        final String n = mc.currentScreen.getClass().getSimpleName();
        return n.contains("MainMenu") || n.equals("GuiCustom");
    }

    private void start(Minecraft mc) {
        mc.gameSettings.pauseOnLostFocus = false;
        originalMode = StereoConfig.stereoscopicMode;
        final String run = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        outDir = new File(mc.mcDataDir, "screenshots/guiprobe/" + run);
        outDir.mkdirs();
        try {
            File f = new File(script);
            if (!f.isAbsolute()) f = new File(mc.mcDataDir, script);
            commands = expand(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
            if (headless) commands.add(0, "fullscreen on");
            note("script " + f + " (" + commands.size() + " commands), output " + outDir);
        } catch (Exception ex) {
            commands = new ArrayList<>();
            note("FAIL could not read script " + script + ": " + ex);
        }
    }

    /** Strips comments and unrolls {@code for mode ... end} blocks. */
    static List<String> expand(List<String> raw) {
        final List<String> out = new ArrayList<>();
        List<String> block = null;
        List<String> modes = null;
        for (String r : raw) {
            final int hash = r.indexOf('#');
            final String l = (hash >= 0 ? r.substring(0, hash) : r).trim();
            if (l.isEmpty()) continue;
            if (block == null && l.startsWith("for mode ")) {
                modes = Arrays.asList(l.substring("for mode ".length()).trim().split("\\s+"));
                block = new ArrayList<>();
            } else if (block != null && l.equals("end")) {
                for (String m : modes) {
                    out.add("mode " + m);
                    for (String b : block) out.add(b.replace("${mode}", m));
                }
                block = null;
            } else if (block != null) {
                block.add(l);
            } else {
                out.add(l);
            }
        }
        if (block != null) throw new IllegalArgumentException("'for mode' without 'end'");
        return out;
    }

    private void run(Minecraft mc, String line) throws Exception {
        final String[] a = line.split("\\s+");
        switch (a[0]) {
            case "world": {
                if (mc.theWorld != null) { note("world: already in a world"); return; }
                final String folder = line.substring("world".length()).trim();
                final WorldSettings ws = new WorldSettings(0L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
                ws.enableCommands();
                mc.launchIntegratedServer(folder, folder, ws);
                worldWait = 0;
                note("world " + folder + (new File(mc.mcDataDir, "saves/" + folder).isDirectory() ? " (existing)" : " (new superflat)"));
                return;
            }
            case "mode":
                StereoConfig.stereoscopicMode = StereoMode.valueOf(a[1]);
                wait = 20;
                note("mode " + a[1]);
                return;
            case "hud":
                mc.gameSettings.hideGUI = !a[1].equals("on");
                note("hud " + a[1]);
                return;
            case "fullscreen": {
                final boolean want = a[1].equals("on");
                if (mc.isFullScreen() != want) {
                    mc.toggleFullscreen();
                    fullscreenToggled = !fullscreenToggled;
                    wait = 40;
                }
                note("fullscreen " + a[1] + " -> display " + mc.displayWidth + "x" + mc.displayHeight + " (settles before next command)");
                return;
            }
            case "shaders": {
                final boolean want = a[1].equals("on");
                final boolean now = shadersEnabled();
                if (originalShaders == null) originalShaders = now;
                if (now != want) {
                    setShaders(mc, want);
                    wait = 100;
                }
                note("shaders " + a[1] + " (was " + (now ? "on" : "off") + ")");
                return;
            }
            case "cmd": {
                final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
                if (server == null) { note("FAIL cmd: no integrated server"); return; }
                final String c = line.substring(4).trim();
                server.getCommandManager().executeCommand(server, c);
                wait = 5;
                note("cmd " + c);
                return;
            }
            case "set": {
                final java.lang.reflect.Field f = StereoConfig.class.getField(a[1]);
                if (!originalConfig.containsKey(a[1])) originalConfig.put(a[1], f.get(null));
                final Class<?> t = f.getType();
                final Object v = t == float.class ? (Object) Float.parseFloat(a[2])
                    : t == boolean.class ? (Object) Boolean.parseBoolean(a[2]) : null;
                if (v == null) { note("FAIL set: unsupported type " + t); return; }
                f.set(null, v);
                wait = 10;
                note("set " + a[1] + " " + v);
                return;
            }
            case "look": {
                final float yaw = Float.parseFloat(a[1]), pitch = Float.parseFloat(a[2]);
                mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = yaw;
                mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = pitch;
                mc.thePlayer.rotationYawHead = mc.thePlayer.prevRotationYawHead = yaw;
                wait = 10;
                note("look " + yaw + " " + pitch + " at " + String.format("%.1f %.1f %.1f",
                    mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ));
                return;
            }
            case "open": {
                final GuiScreen screen = construct(mc, a[1], a.length > 2 ? a[2] : "none");
                mc.displayGuiScreen(screen);
                note("open " + a[1] + " -> " + (mc.currentScreen == null ? "null" : mc.currentScreen.getClass().getName()));
                return;
            }
            case "call": {
                final Class<?> c = Class.forName(a[1]);
                Object o = c.getMethod(a[2]).invoke(null);
                for (int i = 3; i < a.length; i++) {
                    final Method m = o.getClass().getMethod(a[i]);
                    o = m.invoke(o);
                }
                note("call " + line.substring(5) + " -> screen "
                    + (mc.currentScreen == null ? "null" : mc.currentScreen.getClass().getName()));
                return;
            }
            case "close":
                mc.displayGuiScreen(null);
                note("close");
                return;
            case "mouse": {
                final int x = Integer.parseInt(a[1]), y = Integer.parseInt(a[2]);
                org.lwjgl.input.Mouse.setCursorPosition(x, y);
                wait = 2;
                note("mouse " + x + "," + y + " -> reported " + org.lwjgl.input.Mouse.getX() + "," + org.lwjgl.input.Mouse.getY()
                    + " (re-read next shot)");
                return;
            }
            case "wait":
                wait = Integer.parseInt(a[1]);
                return;
            case "shot":
                shot(mc, a[1]);
                return;
            case "quit":
                finish(mc);
                mc.shutdown();
                return;
            default:
                note("FAIL unknown command: " + line);
        }
    }

    private static GuiScreen construct(Minecraft mc, String cls, String arg) throws Exception {
        final Class<?> c = Class.forName(cls);
        if (arg.equals("parent")) {
            final Constructor<?> k = c.getConstructor(GuiScreen.class);
            return (GuiScreen) k.newInstance(mc.currentScreen);
        }
        if (arg.equals("player")) {
            for (Constructor<?> k : c.getConstructors()) {
                final Class<?>[] p = k.getParameterTypes();
                if (p.length == 1 && p[0].isAssignableFrom(mc.thePlayer.getClass()) && EntityPlayer.class.isAssignableFrom(p[0])) {
                    return (GuiScreen) k.newInstance(mc.thePlayer);
                }
            }
            throw new NoSuchMethodException(cls + "(EntityPlayer)");
        }
        return (GuiScreen) c.getConstructor().newInstance();
    }

    private static boolean shadersEnabled() throws Exception {
        final Class<?> iris = Class.forName("net.coderbot.iris.Iris");
        final Object cfg = iris.getMethod("getIrisConfig").invoke(null);
        return (Boolean) cfg.getClass().getMethod("areShadersEnabled").invoke(cfg);
    }

    private static void setShaders(Minecraft mc, boolean on) throws Exception {
        final Class<?> iris = Class.forName("net.coderbot.iris.Iris");
        for (Method m : iris.getMethods()) {
            if (m.getName().equals("toggleShaders") && m.getParameterTypes().length == 2) {
                m.invoke(null, mc, on);
                return;
            }
        }
        throw new NoSuchMethodException("Iris.toggleShaders(Minecraft, boolean)");
    }

    private void shot(Minecraft mc, String name) {
        final String rel = "guiprobe/" + outDir.getName() + "/" + name + ".png";
        final int winW = com.mitchellmarx.stereoscopic.core.StereoDisplay.windowWidth(mc);
        final int winH = com.mitchellmarx.stereoscopic.core.StereoDisplay.windowHeight(mc);
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, rel, winW, winH, mc.getFramebuffer());
        final File f = new File(outDir, name + ".png");
        String metric = "";
        try {
            final BufferedImage img = ImageIO.read(f);
            if (img != null && StereoConfig.stereoscopicMode != StereoMode.OFF) {
                metric = String.format(" eyeDiff=%.2f", eyeDiff(img));
            }
        } catch (Exception ex) {
            metric = " (metric failed: " + ex + ")";
        }
        note("shot " + name + " mode=" + StereoConfig.stereoscopicMode + " " + winW + "x" + winH
            + (winW != mc.displayWidth ? " logical=" + mc.displayWidth + "x" + mc.displayHeight : "")
            + " mouse=" + org.lwjgl.input.Mouse.getX() + "," + org.lwjgl.input.Mouse.getY()
            + " screen=" + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName())
            + (f.isFile() ? "" : " MISSING") + metric);
    }

    /** Mean absolute per-channel difference (0-255) between the left and right halves. */
    static double eyeDiff(BufferedImage img) {
        final int half = img.getWidth() / 2, h = img.getHeight();
        long sum = 0, n = 0;
        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < half; x += 2) {
                final int l = img.getRGB(x, y), r = img.getRGB(x + half, y);
                sum += Math.abs(((l >> 16) & 255) - ((r >> 16) & 255))
                    + Math.abs(((l >> 8) & 255) - ((r >> 8) & 255))
                    + Math.abs((l & 255) - (r & 255));
                n += 3;
            }
        }
        return n == 0 ? 0 : (double) sum / n;
    }

    private void note(String s) {
        LOG.info("[guiprobe] {}", s);
        log.append(String.format("[%6d] ", ticks)).append(s).append('\n');
        if (outDir != null) {
            try {
                Files.write(new File(outDir, "probe-log.txt").toPath(), log.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {
            }
        }
    }

    private void finish(Minecraft mc) {
        if (done) return;
        done = true;
        if (originalMode != null) StereoConfig.stereoscopicMode = originalMode;
        mc.gameSettings.hideGUI = false;
        for (java.util.Map.Entry<String, Object> e : originalConfig.entrySet()) {
            try {
                StereoConfig.class.getField(e.getKey()).set(null, e.getValue());
            } catch (Exception ex) {
                note("FAIL restoring " + e.getKey() + ": " + ex);
            }
        }
        if (originalShaders != null) {
            try {
                if (shadersEnabled() != originalShaders) setShaders(mc, originalShaders);
            } catch (Exception ex) {
                note("FAIL restoring shaders: " + ex);
            }
        }
        if (fullscreenToggled) {
            mc.toggleFullscreen();
            fullscreenToggled = false;
        }
        note("DONE");
    }
}
