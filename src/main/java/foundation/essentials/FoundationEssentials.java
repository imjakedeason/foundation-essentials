package foundation.essentials;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Properties;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Prediction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;

public class FoundationEssentials implements ModInitializer {
    /** Players who have /fly switched on. Cleared when the world closes. */
    private final Set<UUID> flying = new HashSet<>();

    /** Players who have /god switched on. */
    private final Set<UUID> invincible = new HashSet<>();
    /** Where /back returns each player. */
    private final Map<UUID, Location> previous = new HashMap<>();

    private record Location(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch) {
        static Location of(ServerPlayer player) {
            return new Location(player.level().dimension(), player.position(), player.getYRot(), player.getXRot());
        }
    }

    private interface PlayerAction {
        void run(ServerPlayer player, CommandContext<CommandSourceStack> context) throws CommandSyntaxException;
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                register(dispatcher, registryAccess));

        // Death, respawning and dimension changes can reset flight, so restore it.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (flying.contains(player.getUUID()) && !player.getAbilities().mayfly) {
                    player.getAbilities().mayfly = true;
                    player.onUpdateAbilities();
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            flying.clear();
            invincible.clear();
            previous.clear();
        });

        // /god blocks damage, except the kind nothing can block, such as /kill and the void.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !invincible.contains(entity.getUUID()) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                previous.put(player.getUUID(), Location.of(player));
            }
        });
    }

    private void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess) {
        simple(dispatcher, "heal", this::heal);
        simple(dispatcher, "feed", this::feed);
        simple(dispatcher, "fly", this::fly);

        simple(dispatcher, "workbench", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new CraftingMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true; // there is no real crafting table to stand next to
                    }
                }, Component.translatable("container.crafting"))));

        simple(dispatcher, "anvil", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new AnvilMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.repair"))));

        simple(dispatcher, "enderchest", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> ChestMenu.threeRows(id, inventory, p.getEnderChestInventory()),
                Component.translatable("container.enderchest"))));

        dispatcher.register(literal("repair")
                .executes(context -> run(context, this::repairHand))
                .then(literal("all").executes(context -> run(context, this::repairAll))));

        dispatcher.register(literal("exp")
                .executes(context -> run(context, this::showExp))
                .then(literal("show").executes(context -> run(context, this::showExp)))
                .then(literal("give")
                        .then(argument("amount", number(1, 1_000_000))
                                .executes(context -> run(context, (player, c) -> {
                                    player.giveExperiencePoints(c.getArgument("amount", Integer.class));
                                    showExp(player, c);
                                }))
                                .then(literal("levels").executes(context -> run(context, (player, c) -> {
                                    player.giveExperienceLevels(c.getArgument("amount", Integer.class));
                                    showExp(player, c);
                                })))))
                .then(literal("set")
                        .then(argument("level", number(0, 10_000))
                                .executes(context -> run(context, (player, c) -> {
                                    player.setExperienceLevels(c.getArgument("level", Integer.class));
                                    player.setExperiencePoints(0);
                                    showExp(player, c);
                                })))));

        simple(dispatcher, "grindstone", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new GrindstoneMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.grindstone_title"))));

        simple(dispatcher, "loom", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new LoomMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.loom"))));

        simple(dispatcher, "top", this::top);
        simple(dispatcher, "thru", this::thru);

        simple(dispatcher, "cartography", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new CartographyTableMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.cartography_table"))));

        simple(dispatcher, "smithing", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new SmithingMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.upgrade"))));

        simple(dispatcher, "stonecutter", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new StonecutterMenu(id, inventory, here(p)) {
                    @Override
                    public boolean stillValid(Player who) {
                        return true;
                    }
                }, Component.translatable("container.stonecutter"))));

        // Items in a chest that is thrown away when it closes.
        simple(dispatcher, "disposal", (player, context) -> player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> ChestMenu.threeRows(id, inventory, new SimpleContainer(27)),
                Component.literal("Disposal"))));

        simple(dispatcher, "god", this::god);
        simple(dispatcher, "nightvision", this::nightVision);
        simple(dispatcher, "hat", this::hat);
        simple(dispatcher, "more", this::more);
        simple(dispatcher, "back", this::back);
        simple(dispatcher, "spawn", this::spawn);
        simple(dispatcher, "jump", this::jump);

        gameMode(dispatcher, "gms", GameType.SURVIVAL);
        gameMode(dispatcher, "gmc", GameType.CREATIVE);
        gameMode(dispatcher, "gma", GameType.ADVENTURE);
        gameMode(dispatcher, "gmsp", GameType.SPECTATOR);

        dispatcher.register(literal("sethome")
                .executes(context -> run(context, (player, c) -> setHome(player, c, "home")))
                .then(argument("name", StringArgument.word())
                        .executes(context -> run(context, (player, c) ->
                                setHome(player, c, StringArgument.getString(c, "name"))))));
        dispatcher.register(literal("home")
                .executes(context -> run(context, this::defaultHome))
                .then(argument("name", StringArgument.word()).suggests(homeNames())
                        .executes(context -> run(context, (player, c) ->
                                goHome(player, c, StringArgument.getString(c, "name"))))));
        dispatcher.register(literal("delhome")
                .then(argument("name", StringArgument.word()).suggests(homeNames())
                        .executes(context -> run(context, (player, c) ->
                                deleteHome(player, c, StringArgument.getString(c, "name"))))));

        // Our own /give: no "minecraft:" and a full stack by default.
        remove(dispatcher.getRoot(), "give");
        dispatcher.register(literal("give")
                .then(argument("targets", EntityArgument.players())
                        .then(argument("item", ItemArgument.item())
                                .executes(context -> giveCommand(context, -1))
                                .then(argument("count", number(1, 100_000))
                                        .executes(context -> giveCommand(context,
                                                context.getArgument("count", Integer.class)))))));

        // Vanilla commands, made usable with cheats off. Their syntax is unchanged.
        for (String name : new String[] {"effect", "time", "weather", "item"}) {
            unlock(dispatcher.getRoot(), name);
        }

        // Added next to vanilla "/item replace" and "/item modify".
        dispatcher.register(literal("item")
                .then(argument("item", ItemArgument.item())
                        .executes(context -> run(context, (player, c) -> give(player, c, 1)))
                        .then(argument("amount", number(1, 2304))
                                .executes(context -> run(context, (player, c) ->
                                        give(player, c, c.getArgument("amount", Integer.class)))))));

        dispatcher.register(literal("potion")
                .then(argument("effect", StringArgument.word())
                        .suggests(shortNames(Registries.MOB_EFFECT))
                        .executes(context -> run(context, (player, c) -> potion(player, c, 60, 1)))
                        .then(argument("seconds", number(1, 1_000_000))
                                .executes(context -> run(context, (player, c) ->
                                        potion(player, c, c.getArgument("seconds", Integer.class), 1)))
                                .then(argument("level", number(1, 256))
                                        .executes(context -> run(context, (player, c) -> potion(player, c,
                                                c.getArgument("seconds", Integer.class),
                                                c.getArgument("level", Integer.class))))))));

        dispatcher.register(literal("spawner")
                .then(argument("mob", StringArgument.word())
                        .suggests(shortNames(Registries.ENTITY_TYPE))
                        .executes(context -> run(context, this::spawner))));

        dispatcher.register(literal("speed")
                .then(argument("speed", number(1, 10))
                        .executes(context -> run(context, (player, c) ->
                                speed(player, c, player.getAbilities().flying))))
                .then(literal("walk").then(argument("speed", number(1, 10))
                        .executes(context -> run(context, (player, c) -> speed(player, c, false)))))
                .then(literal("fly").then(argument("speed", number(1, 10))
                        .executes(context -> run(context, (player, c) -> speed(player, c, true))))));

        dispatcher.register(literal("thunder")
                .executes(context -> run(context, (player, c) -> vanilla(c,
                        player.level().isThundering() ? "weather clear" : "weather thunder"))));

        // One-word shortcuts for vanilla weather and time commands.
        String[][] shortcuts = {
            {"sun", "weather clear"},
            {"rain", "weather rain"},
            {"day", "time set day"},
            {"noon", "time set noon"},
            {"night", "time set night"},
            {"midnight", "time set midnight"},
        };
        for (String[] shortcut : shortcuts) {
            simple(dispatcher, shortcut[0], (player, c) -> vanilla(c, shortcut[1]));
        }

        // Replace vanilla /enchant so any level and any combination is allowed.
        remove(dispatcher.getRoot(), "enchant");
        dispatcher.register(literal("enchant")
                .executes(context -> run(context, this::listEnchantments))
                .then(enchantWords()));

        // Suggest "haste" rather than "minecraft:haste". Both can still be typed.
        for (String name : new String[] {"effect", "item", "give", "enchant", "potion", "spawner"}) {
            CommandNode<CommandSourceStack> old = dispatcher.getRoot().getChild(name);
            remove(dispatcher.getRoot(), name);
            dispatcher.getRoot().addChild(withShortNames(old));
        }
    }

    // --- helpers ---

    private static void simple(CommandDispatcher<CommandSourceStack> dispatcher, String name, PlayerAction action) {
        dispatcher.register(literal(name).executes(context -> run(context, action)));
    }

    private static int run(CommandContext<CommandSourceStack> context, PlayerAction action) throws CommandSyntaxException {
        action.run(context.getSource().getPlayerOrException(), context);
        return 1;
    }

    private static com.mojang.brigadier.arguments.ArgumentType<Integer> number(int min, int max) {
        return new IntegerArgument(MinMaxBounds.Bounds.between(min, max)).toBrigadier();
    }

    /** /enchant takes up to five words: a name (which may contain spaces) and an optional level. */
    private ArgumentBuilder<CommandSourceStack, ?> enchantWords() {
        RequiredArgumentBuilder<CommandSourceStack, ?> chain = null;
        for (int i = 5; i >= 1; i--) {
            RequiredArgumentBuilder<CommandSourceStack, ?> node = argument("w" + i, StringArgument.word())
                    .executes(context -> run(context, this::enchant));
            if (i == 1) {
                node.suggests(enchantmentNames());
            }
            if (chain != null) {
                node.then(chain);
            }
            chain = node;
        }
        return chain;
    }

    /** Finds a registry entry by its short name, e.g. "haste" or "zombie". */
    private static <T> Holder.Reference<T> find(CommandContext<CommandSourceStack> context,
            ResourceKey<? extends Registry<T>> registry, String typed) {
        String wanted = simplify(typed);
        return context.getSource().getServer().registryAccess().lookupOrThrow(registry).listElements()
                .filter(entry -> simplify(shortName(entry.key().identifier())).equals(wanted))
                .findFirst().orElse(null);
    }

    private static CompletableFuture<Suggestions> suggest(Iterable<String> names, SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : names) {
            if (name.toLowerCase(Locale.ROOT).startsWith(typed)) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    private static ContainerLevelAccess here(Player player) {
        return ContainerLevelAccess.create(player.level(), player.blockPosition());
    }

    private static void reply(CommandContext<CommandSourceStack> context, Component message) {
        context.getSource().sendSuccess(() -> message, false);
    }

    private static void reply(CommandContext<CommandSourceStack> context, String message) {
        reply(context, Component.literal(message));
    }

    /** Removes a command. Brigadier has no public method for this, hence reflection. */
    private static void remove(CommandNode<CommandSourceStack> root, String name) {
        try {
            for (String fieldName : new String[] {"children", "literals", "arguments"}) {
                Field field = CommandNode.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                ((Map<?, ?>) field.get(root)).remove(name);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not replace /" + name, e);
        }
    }

    /** Re-creates a vanilla command without its permission requirement. */
    private static void unlock(CommandNode<CommandSourceStack> root, String name) {
        CommandNode<CommandSourceStack> old = root.getChild(name);
        if (old == null) {
            return;
        }
        remove(root, name);
        ArgumentBuilder<CommandSourceStack, ?> builder = old.createBuilder();
        builder.requires(PermissionPredicates.require(
                Identifier.fromNamespaceAndPath("foundation-essentials", "unlocked"), true));
        CommandNode<CommandSourceStack> copy = builder.build();
        old.getChildren().forEach(copy::addChild);
        root.addChild(copy);
    }

    private static void vanilla(CommandContext<CommandSourceStack> context, String command) {
        context.getSource().getServer().getCommands().performPrefixedCommand(context.getSource(), command);
    }

    private static CommandNode<CommandSourceStack> withShortNames(CommandNode<CommandSourceStack> node) {
        ArgumentBuilder<CommandSourceStack, ?> builder = node.createBuilder();
        if (builder instanceof RequiredArgumentBuilder<?, ?>) {
            @SuppressWarnings("unchecked")
            RequiredArgumentBuilder<CommandSourceStack, ?> argumentBuilder =
                    (RequiredArgumentBuilder<CommandSourceStack, ?>) (Object) builder;
            switch (node.getName()) {
                case "effect" -> argumentBuilder.suggests(shortNames(Registries.MOB_EFFECT));
                case "item" -> argumentBuilder.suggests(shortNames(Registries.ITEM));
                case "mob" -> argumentBuilder.suggests(shortNames(Registries.ENTITY_TYPE));
                default -> { }
            }
        }
        CommandNode<CommandSourceStack> copy = builder.build();
        node.getChildren().forEach(child -> copy.addChild(withShortNames(child)));
        return copy;
    }

    private static <T> com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> shortNames(
            ResourceKey<? extends Registry<T>> registry) {
        return SuggestionProviders.serverOnly((MinecraftServer server,
                CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) ->
                suggest(server.registryAccess().lookupOrThrow(registry).listElementIds()
                        .map(key -> shortName(key.identifier())).toList(), builder));
    }

    /** Drops the "minecraft:" prefix. Names from other mods keep theirs. */
    private static String shortName(Identifier id) {
        return id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? id.getPath() : id.toString();
    }

    private void gameMode(CommandDispatcher<CommandSourceStack> dispatcher, String name, GameType type) {
        simple(dispatcher, name, (player, context) -> {
            player.setGameMode(type);
            reply(context, "Game mode: " + type.getSerializedName());
        });
    }

    // --- teleporting ---

    private boolean teleport(ServerPlayer player, Location target) {
        ServerLevel level = player.level().getServer().getLevel(target.dimension());
        if (level == null) {
            return false;
        }
        previous.put(player.getUUID(), Location.of(player));
        player.teleport(new TeleportTransition(level, target.pos(), Vec3.ZERO,
                target.yaw(), target.pitch(), TeleportTransition.DO_NOTHING));
        player.resetFallDistance();
        return true;
    }

    private void back(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        Location target = previous.get(player.getUUID());
        if (target == null || !teleport(player, target)) {
            context.getSource().sendFailure(Component.literal("There is nowhere to go back to."));
            return;
        }
        reply(context, "Went back.");
    }

    private void spawn(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        ServerLevel overworld = player.level().getServer().overworld();
        Vec3 pos = Vec3.atBottomCenterOf(overworld.getRespawnData().pos());
        teleport(player, new Location(Level.OVERWORLD, pos, player.getYRot(), player.getXRot()));
        reply(context, "Teleported to the world spawn.");
    }

    /** Teleports on top of the block you are looking at. */
    private void jump(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        HitResult hit = player.pick(256.0, 1.0F, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            AABB body = player.getBoundingBox();
            for (int up = 1; up <= 64; up++) {
                Vec3 target = new Vec3(pos.getX() + 0.5, pos.getY() + up, pos.getZ() + 0.5);
                if (player.level().noCollision(player, body.move(target.subtract(player.position())))) {
                    teleport(player, new Location(player.level().dimension(), target,
                            player.getYRot(), player.getXRot()));
                    reply(context, "Jumped.");
                    return;
                }
            }
        }
        context.getSource().sendFailure(Component.literal("Look at a block to jump to."));
    }

    // --- homes, saved inside the world folder ---

    private static Path homesFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("foundation-essentials-homes.properties");
    }

    private static Properties loadHomes(MinecraftServer server) {
        Properties homes = new Properties();
        Path file = homesFile(server);
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                homes.load(reader);
            } catch (IOException e) {
                throw new IllegalStateException("Could not read " + file, e);
            }
        }
        return homes;
    }

    private static void saveHomes(MinecraftServer server, Properties homes) {
        Path file = homesFile(server);
        try (Writer writer = Files.newBufferedWriter(file)) {
            homes.store(writer, "Foundation: Essentials homes: dimension x y z yaw pitch");
        } catch (IOException e) {
            throw new IllegalStateException("Could not save " + file, e);
        }
    }

    private static com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> homeNames() {
        return SuggestionProviders.serverOnly((MinecraftServer server,
                CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) ->
                suggest(loadHomes(server).stringPropertyNames(), builder));
    }

    private void setHome(ServerPlayer player, CommandContext<CommandSourceStack> context, String name) {
        MinecraftServer server = context.getSource().getServer();
        Properties homes = loadHomes(server);
        Location here = Location.of(player);
        homes.setProperty(name, here.dimension().identifier() + " " + here.pos().x + " " + here.pos().y + " "
                + here.pos().z + " " + here.yaw() + " " + here.pitch());
        saveHomes(server, homes);
        reply(context, "Home '" + name + "' set.");
    }

    private void goHome(ServerPlayer player, CommandContext<CommandSourceStack> context, String name) {
        String saved = loadHomes(context.getSource().getServer()).getProperty(name);
        if (saved != null) {
            String[] part = saved.split(" ");
            Location target = new Location(
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(part[0])),
                    new Vec3(Double.parseDouble(part[1]), Double.parseDouble(part[2]), Double.parseDouble(part[3])),
                    Float.parseFloat(part[4]), Float.parseFloat(part[5]));
            if (teleport(player, target)) {
                reply(context, "Welcome to '" + name + "'.");
                return;
            }
        }
        context.getSource().sendFailure(Component.literal("No home called '" + name + "'."));
    }

    /** Plain /home: go to "home" or the only home, otherwise list them. */
    private void defaultHome(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        Set<String> names = loadHomes(context.getSource().getServer()).stringPropertyNames();
        if (names.contains("home")) {
            goHome(player, context, "home");
        } else if (names.size() == 1) {
            goHome(player, context, names.iterator().next());
        } else {
            reply(context, names.isEmpty() ? "No homes yet. Use /sethome." : "Homes: " + String.join(", ", names));
        }
    }

    private void deleteHome(ServerPlayer player, CommandContext<CommandSourceStack> context, String name) {
        MinecraftServer server = context.getSource().getServer();
        Properties homes = loadHomes(server);
        if (homes.remove(name) == null) {
            context.getSource().sendFailure(Component.literal("No home called '" + name + "'."));
            return;
        }
        saveHomes(server, homes);
        reply(context, "Home '" + name + "' deleted.");
    }

    // --- commands ---

    private void god(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        boolean enable = !invincible.remove(player.getUUID());
        if (enable) {
            invincible.add(player.getUUID());
        }
        reply(context, "God mode " + (enable ? "enabled." : "disabled."));
    }

    private void nightVision(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        boolean enable = !player.hasEffect(MobEffects.NIGHT_VISION);
        if (enable) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,
                    MobEffectInstance.INFINITE_DURATION, 0, false, false));
        } else {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
        reply(context, "Night vision " + (enable ? "enabled." : "disabled."));
    }

    private void hat(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        ItemStack held = player.getMainHandItem();
        ItemStack worn = player.getItemBySlot(EquipmentSlot.HEAD);
        if (held.isEmpty() && worn.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Hold something to wear."));
            return;
        }
        player.setItemSlot(EquipmentSlot.HEAD, held);
        player.setItemSlot(EquipmentSlot.MAINHAND, worn);
        reply(context, held.isEmpty() ? "Hat removed." : "Enjoy your new hat.");
    }

    private void more(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Hold the item you want more of."));
            return;
        }
        held.setCount(held.getMaxStackSize());
        reply(context, "Stack filled.");
    }

    /** /give: amount -1 means one full stack of that item. */
    private static int giveCommand(CommandContext<CommandSourceStack> context, int amount)
            throws CommandSyntaxException {
        ItemStack sample = ItemArgument.getItem(context, "item").createItemStack(1);
        int total = amount > 0 ? amount : sample.getMaxStackSize();
        java.util.Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        for (ServerPlayer target : targets) {
            for (int left = total; left > 0; ) {
                int count = Math.min(left, sample.getMaxStackSize());
                target.getInventory().placeItemBackInInventory(sample.copyWithCount(count), Prediction.SERVER_ONLY);
                left -= count;
            }
        }
        String who = targets.size() == 1 ? targets.iterator().next().getName().getString() : targets.size() + " players";
        reply(context, "Gave " + total + " x " + sample.getHoverName().getString() + " to " + who);
        return targets.size();
    }

    private void give(ServerPlayer player, CommandContext<CommandSourceStack> context, int amount)
            throws CommandSyntaxException {
        ItemInput input = ItemArgument.getItem(context, "item");
        ItemStack sample = input.createItemStack(1);
        for (int left = amount; left > 0; ) {
            int count = Math.min(left, sample.getMaxStackSize());
            ItemStack stack = sample.copyWithCount(count);
            // Adds to the inventory, or drops it if the inventory is full.
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
            left -= count;
        }
        reply(context, "Gave " + amount + " x " + sample.getHoverName().getString());
    }

    private void potion(ServerPlayer player, CommandContext<CommandSourceStack> context, int seconds, int level) {
        Holder<MobEffect> effect = find(context, Registries.MOB_EFFECT, StringArgument.getString(context, "effect"));
        if (effect == null) {
            context.getSource().sendFailure(Component.literal("Unknown effect."));
            return;
        }
        ItemStack held = player.getMainHandItem();
        boolean editable = held.is(Items.POTION) || held.is(Items.SPLASH_POTION)
                || held.is(Items.LINGERING_POTION) || held.is(Items.TIPPED_ARROW);
        ItemStack stack = editable ? held : new ItemStack(Items.POTION);
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        stack.set(DataComponents.POTION_CONTENTS,
                contents.withEffectAdded(new MobEffectInstance(effect, seconds * 20, level - 1)));
        if (!editable) {
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
        reply(context, editable ? "Effect added to the held item." : "Potion created.");
    }

    private void spawner(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        HitResult hit = player.pick(6.0, 1.0F, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            if (player.level().getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) {
                Holder<EntityType<?>> mob = find(context, Registries.ENTITY_TYPE, StringArgument.getString(context, "mob"));
                if (mob == null) {
                    context.getSource().sendFailure(Component.literal("Unknown mob."));
                    return;
                }
                EntityType<?> type = mob.value();
                spawner.setEntityId(type, player.getRandom());
                spawner.setChanged();
                BlockState state = player.level().getBlockState(pos);
                player.level().sendBlockUpdated(pos, state, state, 3);
                reply(context, Component.literal("Spawner now spawns ").append(type.getDescription()));
                return;
            }
        }
        context.getSource().sendFailure(Component.literal("Look at a monster spawner."));
    }

    private void speed(ServerPlayer player, CommandContext<CommandSourceStack> context, boolean flight) {
        int speed = context.getArgument("speed", Integer.class); // 1 is normal
        if (flight) {
            player.getAbilities().setFlyingSpeed(0.05F * speed);
            player.onUpdateAbilities();
        } else {
            player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1 * speed);
        }
        reply(context, (flight ? "Fly" : "Walk") + " speed set to " + speed + ".");
    }

    private void top(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        int y = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING,
                player.blockPosition().getX(), player.blockPosition().getZ());
        previous.put(player.getUUID(), Location.of(player));
        player.teleportTo(player.getX(), y, player.getZ());
        player.resetFallDistance();
        reply(context, "Teleported to the top.");
    }

    /** Goes through the wall you face. Looking steeply up or down goes through ceilings or floors. */
    private void thru(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        Vec3 look = player.getLookAngle();
        boolean vertical = Math.abs(player.getXRot()) > 60;
        Vec3 direction = vertical
                ? new Vec3(0, Math.signum(look.y), 0)
                : new Vec3(look.x, 0, look.z).normalize();
        AABB body = player.getBoundingBox();
        boolean inWall = false;

        for (double distance = 0.25; distance <= 48; distance += 0.25) {
            Vec3 step = direction.scale(distance);
            if (!inWall) {
                if (distance > 8) {
                    break; // no wall close enough
                }
                inWall = !player.level().noCollision(player, body.move(step));
                continue;
            }
            // Past the wall: find room to stand, allowing a floor up to one block higher.
            for (double lift : new double[] {0, 0.5, 1}) {
                if (player.level().noCollision(player, body.move(step.add(0, lift, 0)))) {
                    previous.put(player.getUUID(), Location.of(player));
                    player.teleportTo(player.getX() + step.x, player.getY() + step.y + lift, player.getZ() + step.z);
                    player.resetFallDistance();
                    reply(context, "Whoosh.");
                    return;
                }
            }
        }
        context.getSource().sendFailure(Component.literal(
                inWall ? "No free space behind that wall." : "No wall in front of you."));
    }

    private void heal(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(20.0F);
        player.setAirSupply(player.getMaxAirSupply());
        player.clearFire();
        // Clear harmful effects only, so your buffs stay.
        for (MobEffectInstance effect : new ArrayList<>(player.getActiveEffects())) {
            if (!effect.getEffect().value().isBeneficial()) {
                player.removeEffect(effect.getEffect());
            }
        }
        reply(context, "You have been healed.");
    }

    private void feed(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(20.0F);
        reply(context, "Your hunger is satisfied.");
    }

    private void fly(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        boolean enable = !flying.contains(player.getUUID());
        if (enable) {
            flying.add(player.getUUID());
        } else {
            flying.remove(player.getUUID());
        }
        boolean naturallyFlies = player.isCreative() || player.isSpectator();
        player.getAbilities().mayfly = enable || naturallyFlies;
        if (!player.getAbilities().mayfly) {
            player.getAbilities().flying = false;
            player.resetFallDistance(); // don't die from switching off mid-air
        }
        player.onUpdateAbilities();
        reply(context, "Flight " + (enable ? "enabled." : "disabled."));
    }

    private static boolean repair(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged()) {
            return false;
        }
        stack.setDamageValue(0);
        return true;
    }

    private void repairHand(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        reply(context, repair(player.getMainHandItem()) ? "Item repaired." : "That item does not need repair.");
    }

    private void repairAll(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (repair(player.getInventory().getItem(slot))) {
                count++;
            }
        }
        reply(context, "Repaired " + count + " item(s).");
    }

    private void showExp(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        int points = Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        reply(context, "Level " + player.experienceLevel + ", " + points + "/"
                + player.getXpNeededForNextLevel() + " points to the next level.");
    }

    /** Plain /enchant: what vanilla allows on the held item. */
    private void listEnchantments(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Hold an item to see its enchantments."));
            return;
        }
        String item = stack.getHoverName().getString();
        List<Holder.Reference<Enchantment>> fitting = enchantments(context)
                .filter(enchantment -> enchantment.value().canEnchant(stack))
                .sorted(Comparator.comparing(enchantment -> shortName(enchantment.key().identifier())))
                .toList();
        if (fitting.isEmpty()) {
            context.getSource().sendFailure(Component.literal(item + " isn't enchantable."));
            return;
        }
        MutableComponent message = Component.literal("Enchantments for " + item + ": ")
                .withStyle(ChatFormatting.AQUA);
        String separator = "";
        for (Holder.Reference<Enchantment> enchantment : fitting) {
            message.append(Component.literal(separator + shortName(enchantment.key().identifier()))
                    .withStyle(ChatFormatting.WHITE));
            message.append(Component.literal(" (" + enchantment.value().getMaxLevel() + ")")
                    .withStyle(ChatFormatting.GRAY));
            separator = ", ";
        }
        reply(context, message);
    }

    private static Stream<Holder.Reference<Enchantment>> enchantments(CommandContext<CommandSourceStack> context) {
        return context.getSource().getServer().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements();
    }

    /** Lower case without spaces or underscores, so "Silk_Touch" and "silktouch" match. */
    private static String simplify(String name) {
        return name.toLowerCase(Locale.ROOT).replace("minecraft:", "").replace(" ", "").replace("_", "");
    }

    /** Suggests every enchantment's full name and every nickname. */
    private static com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> enchantmentNames() {
        return SuggestionProviders.serverOnly((MinecraftServer server,
                CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) -> {
            Set<String> names = new java.util.TreeSet<>(ALIASES.keySet());
            server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
                    .forEach(e -> names.add(shortName(e.key().identifier())));
            return suggest(names, builder);
        });
    }

    /** Nicknames on the right all mean the enchantment on the left. */
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        alias("protection", "protect prot");
        alias("fire_protection", "fireprotect fireprot firep");
        alias("feather_falling", "fallprotection fallprot fallp featherfall");
        alias("blast_protection", "blastprotect blastprot blastp explosionprotection expprot");
        alias("projectile_protection", "projectileprotect projectilep projprot pp");
        alias("respiration", "oxygen");
        alias("aqua_affinity", "aqua waterworker");
        alias("depth_strider", "depth strider");
        alias("frost_walker", "frost");
        alias("soul_speed", "soul souls");
        alias("swift_sneak", "swift sneak");
        alias("sharpness", "sharp alldamage alldmg");
        alias("smite", "undeaddamage");
        alias("bane_of_arthropods", "bane arthropods ardmg");
        alias("knockback", "kb");
        alias("fire_aspect", "fire firea fireasspect");
        alias("looting", "loot mobloot");
        alias("sweeping_edge", "sweep sweeping");
        alias("efficiency", "eff digspeed");
        alias("silk_touch", "silk");
        alias("unbreaking", "durability dura");
        alias("fortune", "fort");
        alias("power", "arrowdamage");
        alias("punch", "arrowknockback arrowkb");
        alias("flame", "firearrow");
        alias("infinity", "infinite infarrows");
        alias("luck_of_the_sea", "luck lots");
        alias("riptide", "rip");
        alias("impaling", "impale");
        alias("channeling", "channel");
        alias("multishot", "multi");
        alias("quick_charge", "quick");
        alias("piercing", "pierce");
        alias("wind_burst", "wind");
        alias("mending", "mend");
        alias("thorns", "thorn");
        alias("lure", "lur");
        alias("loyalty", "loyal");
        alias("density", "dense");
        alias("breach", "br");
        alias("lunge", "lung");
        alias("binding_curse", "binding bindingc curseofbinding");
        alias("vanishing_curse", "vanishing vanishingc curseofvanishing");
    }

    private static void alias(String enchantment, String nicknames) {
        for (String nickname : nicknames.split(" ")) {
            ALIASES.put(nickname, enchantment);
        }
    }

    private void enchant(ServerPlayer player, CommandContext<CommandSourceStack> context) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Hold the item you want to enchant."));
            return;
        }
        // The last word is the level if it is a number; everything before it is the name.
        StringBuilder words = new StringBuilder();
        for (int i = 1; i <= 5; i++) {
            try {
                words.append(words.length() > 0 ? " " : "").append(StringArgument.getString(context, "w" + i));
            } catch (IllegalArgumentException e) {
                break;
            }
        }
        String name = words.toString().trim();
        int level = 1;
        int space = name.lastIndexOf(' ');
        if (space > 0 && name.substring(space + 1).matches("[0-9]+")) {
            String number = name.substring(space + 1);
            level = number.length() > 3 ? 1000 : Integer.parseInt(number);
            name = name.substring(0, space);
        }
        if (level < 1 || level > 255) {
            context.getSource().sendFailure(Component.literal("The level must be from 1 to 255."));
            return;
        }
        String typed = simplify(name);
        String wanted = simplify(ALIASES.getOrDefault(typed, typed));
        Holder<Enchantment> enchantment = enchantments(context)
                .filter(candidate -> simplify(shortName(candidate.key().identifier())).equals(wanted))
                .findFirst()
                .orElse(null);
        if (enchantment == null) {
            context.getSource().sendFailure(Component.literal("There is no enchantment called '" + name + "'."));
            return;
        }
        stack.enchant(enchantment, level);
        reply(context, Component.literal("Applied ").append(Enchantment.getFullname(enchantment, level)));
    }
}
