package at.dumphey.itemeditor.textures;

import at.dumphey.itemeditor.UltimateItemsEditor;
import at.dumphey.itemeditor.itemeditor.ItemEditor;
import at.dumphey.itemeditor.itemeditor.modules.home.EditorCategory;
import at.dumphey.itemeditor.ui.items.ActionUiItem;
import at.dumphey.itemeditor.utils.ItemBuilder;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TextureModule implements Listener {
    private final UltimateItemsEditor plugin;
    private final Path root, models;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "UltimateItemsEditor-Pack");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean rebuildQueued = new AtomicBoolean();
    private final Map<UUID, UUID> offered = new HashMap<>();
    private final Set<UUID> optedIn = new HashSet<>();
    private final Set<UUID> loaded = new HashSet<>();
    private volatile TexturePack.Build active;
    private volatile TexturePack.Build previous;
    private volatile boolean closed;
    private volatile List<String> problems = List.of();
    private List<String> stamp;
    private volatile long buildMillis;
    private volatile String lastFailure;
    private boolean distributionFailed;
    private record Delivery(String url, boolean http, String bind, int port, boolean onJoin) {
        static Delivery from(org.bukkit.configuration.Configuration config) {
            return new Delivery(config.getString("textures.pack-url-base", "").trim(),
                    config.getBoolean("textures.http.enabled", false),
                    config.getString("textures.http.bind", "127.0.0.1"),
                    config.getInt("textures.http.port", 8787), config.getBoolean("textures.offer-on-join", false));
        }
    }

    private Delivery delivery;

    public boolean sameDelivery() {
        return !distributionFailed && !closed && Delivery.from(plugin.getConfig()).equals(delivery);
    }
    private URI publicUrl;
    private HttpServer server;
    private ThreadPoolExecutor downloads;

    public TextureModule(UltimateItemsEditor plugin) {
        this.plugin = plugin;
        root = plugin.getDataFolder().toPath().resolve("textures");
        models = root.resolve("models");
    }

    public void start() {
        delivery = Delivery.from(plugin.getConfig());
        try {
            String address = delivery.url();
            if (!address.isEmpty()) {
                URI url = URI.create(address.endsWith("/") ? address : address + "/");
                if (!Set.of("http", "https").contains(url.getScheme()) || url.getHost() == null
                        || url.getUserInfo() != null || url.getRawQuery() != null || url.getRawFragment() != null)
                    throw new IOException("textures.pack-url-base debe ser una URL HTTP(S) sin parámetros");
                if (delivery.http()) startHttp();
                publicUrl = url;
            }
        } catch (IOException | RuntimeException error) {
            distributionFailed = true;
            if (server != null) server.stop(0);
            if (downloads != null) downloads.shutdownNow();
            plugin.getLogger().warning("Distribución de texturas deshabilitada: " + error.getMessage());
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerMenu();
        worker.scheduleWithFixedDelay(this::watch, 5, 5, TimeUnit.SECONDS);

    }

    public void registerMenu() {
        var menu = ItemEditor.INSTANCE.getEditorMenu();
        menu.registerCategory(new EditorCategory("textures", "Texturas y modelos", "Aspecto del equipo",
                Material.PAINTING, Material.CYAN_STAINED_GLASS_PANE, 35, null));
        menu.registerOption("textures", "models", 10, (screen, player) ->
                new ActionUiItem(screen, player, ItemBuilder.uiItem(Material.PAINTING, "Modelos 3D"),
                        () -> ItemEditor.INSTANCE.getUiManager().open(player, new TexturePicker(player, this))));
    }

    public Set<UUID> optedPlayers() { return Set.copyOf(optedIn); }

    public void restoreOptedPlayers(Set<UUID> players) {
        optedIn.addAll(players);
        for (Player player : plugin.getServer().getOnlinePlayers())
            if (optedIn.contains(player.getUniqueId())) offer(player);
    }

    private void startHttp() throws IOException {
        String bind = delivery.bind();
        int port = delivery.port();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(bind), port), 16);
        downloads = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8), task -> {
            Thread thread = new Thread(task, "UltimateItemsEditor-Pack-HTTP");
            thread.setDaemon(true);
            return thread;
        }, new ThreadPoolExecutor.CallerRunsPolicy());
        server.setExecutor(downloads);
        server.createContext("/", exchange -> {
            try {
                String method = exchange.getRequestMethod();
                if (!method.equals("GET") && !method.equals("HEAD")) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                String path = exchange.getRequestURI().getRawPath();
                TexturePack.Build build = active;
                if (!matches(build, path)) build = previous;
                if (!matches(build, path)) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type", "application/zip");
                exchange.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
                if (method.equals("HEAD")) {
                    exchange.getResponseHeaders().set("Content-Length", String.valueOf(build.zip().length));
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    exchange.sendResponseHeaders(200, build.zip().length);
                    exchange.getResponseBody().write(build.zip());
                }
            } finally { exchange.close(); }
        });
        server.start();
    }

    private static boolean matches(TexturePack.Build build, String path) {
        return build != null && path.equals("/" + filename(build));
    }

    private static String filename(TexturePack.Build build) { return "uie-" + build.digest() + ".zip"; }

    private List<String> fingerprint() throws IOException {
        if (Files.isSymbolicLink(root)) throw new IOException("Directorio de texturas inválido");
        Files.createDirectories(models);
        Path images = root.resolve("textures");
        Files.createDirectories(images);
        if (!Files.isDirectory(images, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Directorio de PNG inválido");
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(models, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Directorio de modelos inválido");
        List<String> result = new ArrayList<>();
        for (Path dir : TexturePack.sources(models)) {
            String filename = dir.getFileName().toString();
            if (Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
                for (String name : List.of("model-settings.json", "model.json", "texture.png", "texture.png.mcmeta"))
                    stampFile(dir.resolve(name), result);
            } else {
                String id = filename.substring(0, filename.lastIndexOf('.'));
                stampFile(dir, result);
                stampFile(models.resolve(id + ".settings.json"), result);
                stampFile(images.resolve(id + ".png"), result);
                stampFile(images.resolve(id + ".png.mcmeta"), result);
            }
        }
        return result;
    }

    private void stampFile(Path file, List<String> result) throws IOException {
        String name = root.relativize(file).toString();
        try {
            var attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            result.add(name + ":" + attrs.size() + ":" + attrs.lastModifiedTime());
        } catch (NoSuchFileException missing) {
            result.add(name + ":missing");
        }
    }

    private void watch() {
        try {
            rebuild(false);
        } catch (IOException | RuntimeException error) {
            String message = "No se pudo reconstruir el paquete: " + error.getMessage();
            if (!message.equals(lastFailure)) plugin.getLogger().warning(message);
            lastFailure = message;
        }
    }

    private String rebuild(boolean force) throws IOException {
        if (closed) throw new IOException("Texturas desactivadas");
        long started = System.nanoTime();
        List<String> scanned = fingerprint();
        if (!force && scanned.equals(stamp) && lastFailure == null) return "";
        TexturePack.Build next = TexturePack.build(models);
        if (!scanned.equals(fingerprint())) throw new IOException("Los archivos siguen cambiando. Se reintentará automáticamente.");
        publish(next);
        lastFailure = null;
        buildMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        List<String> oldProblems = problems;
        problems = next.rejected();
        if (!oldProblems.equals(problems)) problems.forEach(plugin.getLogger()::warning);
        stamp = scanned;
        return next.models().size() + " modelos válidos · " + problems.size() + " rechazados · " + buildMillis + " ms"
                + (problems.isEmpty() ? "" : " · " + problems.get(0) + " · /ie textures status")
                + (distributionFailed ? " · Falló la distribución HTTP" : "");
    }

    public void reload(java.util.function.BiConsumer<Boolean, String> done) {
        if (!rebuildQueued.compareAndSet(false, true)) {
            done.accept(false, "Ya hay una compilación del paquete en curso");
            return;
        }
        worker.execute(() -> {
            try {
                String result = rebuild(true);
                boolean ok = problems.isEmpty() && !distributionFailed;
                runMain(() -> done.accept(ok, result));
            } catch (IOException | RuntimeException ex) {
                lastFailure = "Error al compilar el paquete: " + ex.getMessage();
                runMain(() -> done.accept(false, "Error al compilar el paquete: " + ex.getMessage()));
            } finally { rebuildQueued.set(false); }
        });
    }

    private void publish(TexturePack.Build next) throws IOException {
        TexturePack.Build current = active;
        if (closed) throw new InterruptedIOException("Texturas desactivadas");
        Path target = root.resolve(filename(next));
        boolean unchanged = current != null && current.digest().equals(next.digest());
        if (unchanged && sameFile(target, next.zip())) return;
        Path tmp = Files.createTempFile(root, "pack-", ".tmp");
        try {
            Files.write(tmp, next.zip());
            if (closed) throw new InterruptedIOException("Texturas desactivadas");
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(tmp); }
        if (unchanged) return;
        TexturePack.Build expired = previous;
        previous = current;
        active = next;
        if (expired != null && !expired.digest().equals(next.digest())) {
            try { Files.deleteIfExists(root.resolve(filename(expired))); }
            catch (IOException ignored) { plugin.getLogger().fine("No se pudo retirar el ZIP anterior"); }
        }
        runMain(() -> {
            for (Player player : plugin.getServer().getOnlinePlayers())
                if (optedIn.contains(player.getUniqueId())) offer(player);
        });
    }

    private static boolean sameFile(Path path, byte[] bytes) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) != bytes.length) return false;
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] buffer = new byte[8192];
            int offset = 0;
            while (offset < bytes.length) {
                int n = input.read(buffer);
                if (n <= 0 || n > bytes.length - offset || !Arrays.equals(buffer, 0, n, bytes, offset, offset+n)) return false;
                offset += n;
            }
            return input.read() == -1;
        }
    }

    private void runMain(Runnable action) {
        if (closed) return;
        try { plugin.getServer().getScheduler().runTask(plugin, () -> { if (!closed) action.run(); }); }
        catch (org.bukkit.plugin.IllegalPluginAccessException ignored) { /* Server stopping. */ }
    }

    private void offer(Player player) {
        TexturePack.Build build = active;
        if (publicUrl == null || build == null || build.models().isEmpty()) {
            remove(player);
            return;
        }
        UUID id = UUID.nameUUIDFromBytes(build.hash());
        if (id.equals(offered.get(player.getUniqueId()))) return;
        remove(player);
        try {
            offered.put(player.getUniqueId(), id);
            player.addResourcePack(id, publicUrl.resolve(filename(build)).toString(), build.hash().clone(),
                    "Modelos y texturas opcionales de UltimateItemsEditor", false);
        } catch (RuntimeException error) {
            offered.remove(player.getUniqueId());
            player.sendMessage("§cNo se pudo enviar el paquete. Reintenta con /uiepack.");
            plugin.getLogger().warning("Error al ofrecer el paquete a " + player.getName() + ": " + error.getMessage());
        }
    }

    private void remove(Player player) {
        UUID id = offered.remove(player.getUniqueId());
        loaded.remove(player.getUniqueId());
        if (id != null) player.removeResourcePack(id);
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        if (!delivery.onJoin()) return;
        optedIn.add(event.getPlayer().getUniqueId());
        offer(event.getPlayer());
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        optedIn.remove(id);
        offered.remove(id);
        loaded.remove(id);
    }

    @EventHandler public void onStatus(PlayerResourcePackStatusEvent event) {
        Player player = event.getPlayer();
        UUID id = offered.get(player.getUniqueId());
        if (id == null || !id.equals(event.getID())) return;
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(player.getUniqueId());
            case ACCEPTED, DOWNLOADED -> { }
            default -> {
                optedIn.remove(player.getUniqueId());
                remove(player);
                player.sendMessage("Paquete de UltimateItemsEditor sin aplicar. Puedes reintentarlo con /uiepack.");
            }
        }
    }

    public void stop() {
        closed = true;
        HandlerList.unregisterAll(this);
        worker.shutdownNow();
        for (Player player : plugin.getServer().getOnlinePlayers()) remove(player);
        if (server != null) server.stop(0);
        if (downloads != null) downloads.shutdownNow();
    }

    List<TexturePack.Model> compatible(ItemStack item) {
        TexturePack.Build build = active;
        if (build == null || item == null) return List.of();
        String material = item.getType().getKey().getKey();
        return build.byMaterial().getOrDefault(material, List.of());
    }

    boolean apply(ItemStack item, String id) {
        TexturePack.Build build = active;
        TexturePack.Model model = build == null ? null : build.byId().get(id);
        if (item == null || model == null || !model.materials().contains(item.getType().getKey().getKey())) return false;
        return select(item, id);
    }

    static String selected(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return "";
        var strings = item.getItemMeta().getCustomModelDataComponent().getStrings();
        return !strings.isEmpty() && strings.get(0).startsWith(TexturePack.PREFIX)
                ? strings.get(0).substring(TexturePack.PREFIX.length()) : "";
    }

    static boolean select(ItemStack item, String id) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.hasItemModel()) return false;
        var data = meta.getCustomModelDataComponent();
        List<String> strings = new ArrayList<>(data.getStrings());
        if (!strings.isEmpty() && !strings.get(0).isEmpty()
                && !strings.get(0).startsWith(TexturePack.PREFIX)) return false;
        if (strings.isEmpty()) strings.add(TexturePack.PREFIX + id);
        else strings.set(0, TexturePack.PREFIX + id);
        data.setStrings(strings);
        meta.setCustomModelDataComponent(data);
        return item.setItemMeta(meta);
    }

    static boolean reset(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        var data = meta.getCustomModelDataComponent();
        List<String> strings = new ArrayList<>(data.getStrings());
        if (strings.isEmpty() || !strings.get(0).startsWith(TexturePack.PREFIX)) return false;
        if (strings.size() == 1) strings.clear();
        else strings.set(0, "");
        data.setStrings(strings);
        if (strings.isEmpty() && data.getFloats().isEmpty() && data.getFlags().isEmpty() && data.getColors().isEmpty())
            meta.setCustomModelDataComponent(null);
        else meta.setCustomModelDataComponent(data);
        return item.setItemMeta(meta);
    }

    boolean hasPack(Player player) { return loaded.contains(player.getUniqueId()); }

    public String summary() {
        TexturePack.Build build = active;
        return (build == null ? "Sin paquete" : build.models().size() + " modelos · "
                + build.zip().length / 1024 + " KiB · " + buildMillis + " ms")
                + " · " + loaded.size() + " clientes · " + problems.size() + " rechazados"
                + (lastFailure != null ? " §cError de compilación" : "")
                + (distributionFailed ? " §cError de distribución" : publicUrl == null ? " §eSin URL pública" : "");
    }

    public void command(CommandSender sender, String[] args, boolean admin) {
        String sub = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if ((sub.equals("pack") || sub.equals("off")) && sender instanceof Player player) {
            if (sub.equals("off")) {
                optedIn.remove(player.getUniqueId());
                remove(player);
                player.sendMessage("Paquete opcional retirado.");
            } else if (publicUrl == null || active == null || active.models().isEmpty()) {
                player.sendMessage("Todavía no hay un paquete disponible.");
            } else {
                optedIn.add(player.getUniqueId());
                offer(player);
            }
            return;
        }
        if (!admin) {
            sender.sendMessage("/uiepack | /uiepack off");
            return;
        }
        switch (sub) {
            case "reload" -> reload((ok, message) -> sender.sendMessage((ok ? "§a" : "§c") + message));
            case "status" -> {
                TexturePack.Build build = active;
                sender.sendMessage(summary());
                if (build != null) sender.sendMessage(filename(build));
                if (lastFailure != null) sender.sendMessage("§c" + lastFailure);
                if (publicUrl == null) sender.sendMessage("Distribución desactivada. Revisa textures.pack-url-base.");
                problems.stream().limit(10).forEach(sender::sendMessage);
            }
            default -> sender.sendMessage("/ie textures reload | status | pack | off");
        }
    }
}
