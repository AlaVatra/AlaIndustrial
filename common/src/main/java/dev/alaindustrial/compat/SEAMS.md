# Version facades of Ala Industrial

This is the register of the version facades (ADR-036): every class whose name and signatures are the same on
the 26.3 line (`main`) and the 26.2 line (`mc/26.2`) while its body is that line's own. This copy is the 26.4 line's
(MOD-1059): its tables carry a 26.4 column, and a 26.3 cell that starts with «needed» names the twin the 26.3 line
still has to get before the 26.4 caller can be cherry-picked there. Code outside these
packages calls the facade instead of the Minecraft API it wraps, so the caller is the same source on both lines
and a port is a plain `git cherry-pick -x`; the adaptation, if any, lands in the facade body of the target line.

The roots: `dev.alaindustrial.compat` (server-safe) and `dev.alaindustrial.compat.client` (client types in the
signature) in `common/src/main`; `dev.alaindustrial.gametest.compat` in `common/src/gametest` (on NeoForge the
gametest source set is its own JPMS module and cannot share a package with the main one); `dev.alaindustrial.compat`
in `fabric/src/gametest` for the L3 client lane; `dev.alaindustrial.compat` in `neoforge/src/main` for a NeoForge API
whose signature differs between the lines (MOD-906); `dev.alaindustrial.compat` in `forge/src/main` for the same
on Forge (both lines since stage 5 of MOD-962). Subpackages that integrate other mods (`compat.rei`,
`compat.modmenu`, `client.compat.jei`) are not facades. Whatever this register says, the javadoc of each twin is
the authority on what its line does and why (javap evidence included).

## How it is held

- Bytecode, `VersionedApiRules.versionedApiIsCalledOnlyThroughItsFacade` (MOD-703): outside `compat` and
  `compat.client`, no class of `common/src/main` or `common/src/gametest` calls `PoseStack.rotate`/`rotateDegrees`,
  `PoseStack.mulPose(Quaternionfc)`, the bone-meal trio (`isValidBonemealTarget`, `isBonemealSuccess`,
  `performBonemeal`), `drop(ItemStack, …)` on a player or `Inventory.placeItemBackInInventory`;
  `ArchitectureRulesNegativeControl` proves on fixtures that the rule can fail and on the production classes that
  each of the three facades calls one of the listed members on the line it runs on.
- Text, `docs/tools/arch/arch_check.py`: `no-mouse-button-literals-outside-facades`,
  `content-manifest-has-no-version-tokens` (MOD-719), `right-click-tools-go-through-seam` (MOD-704),
  `chunk-waits-and-glfw-stay-in-facades` (MOD-703: `.waitForChunksRender(` and GLFW only inside the facade roots
  — `L3Chunks`, the 26.2 `Keyboard` — across `src/main` and `src/gametest` of the three subprojects).
- Byte equality of everything else: `docs/tools/lines/line_seam_check.py` (MOD-719) — outside the facade roots the Java
  sources of the two lines are byte-equal, and today's remainder is the ratchet
  `docs/standards/line_seam_baseline.json`.

## `dev.alaindustrial.compat` (common/src/main)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `LineBlockProps` | `Properties popsOnPush(Properties)`, `Properties pinnedAgainstPistons(Properties)`, `Properties washedAwayByFluids(Properties)`, `Properties seeThrough(Properties)`, `Properties silent(Properties)` | the 26.3 bodies; `silent` is `noSound()` — the block names no `block_sound_set` | `PushReaction.POPPED`, `IMMOVEABLE`; washing is the `#minecraft:washed_away_by_fluids` tag, the properties stay as they are; `seeThrough` passes `isViewBlocking` a four-argument predicate (with the entity's box); `silent` is needed: `sound(SoundType.EMPTY)` | `PushReaction.DESTROY`, `BLOCK`; washing is `forceSolidOff()`; `seeThrough`'s `isViewBlocking` predicate takes three arguments; `silent` not written yet | MOD-703, MOD-795, MOD-1059 |
| `ServerDrops` | `void drop(Player, ItemStack)`, `void placeBackInInventory(Player, ItemStack)` | the 26.3 body, unchanged (compiles on 26.4) | `drop(stack, false, Prediction.SERVER_ONLY)`, `placeItemBackInInventory(stack, Prediction.SERVER_ONLY)` | `drop(stack, false)`, `placeItemBackInInventory(stack)` | MOD-703 |
| `Invulnerability` | `int graceTicks(Entity)`, `void setGraceTicks(Entity, int)`, `boolean isPermanent(Entity)`, `void setPermanent(Entity, boolean)` | the 26.3 body, unchanged (compiles on 26.4) | the grace window is `LivingEntity.damageCooldownTime` (`0` and no-op for a non-living entity; `get/setInvulnerableTime` is a different timer that blocks all damage, MOD-841), `isPermanentlyInvulnerable`/`setPermanentlyInvulnerable` | the public field `invulnerableTime`, `isInvulnerable`/`setInvulnerable` | MOD-703, MOD-841, MOD-962 |
| `Bonemeal` | `boolean isValidTarget(BonemealableBlock, LevelReader, BlockPos, BlockState)`, `boolean isSuccess(BonemealableBlock, Level, RandomSource, BlockPos, BlockState)`, `void perform(BonemealableBlock, ServerLevel, RandomSource, BlockPos, BlockState)` | the 26.3 body, unchanged (compiles on 26.4) | the trio with `BonemealSource.INTERACTION` | the trio without a source | MOD-703 |
| `LineSounds` | `SoundEvent hoeTill()`; the block sound sets `AMETHYST`, `ANVIL`, `BAMBOO`, `BASALT`, `CALCITE`, `CHAIN`, `COPPER`, `DEEPSLATE`, `GLASS`, `GRASS`, `GRAVEL`, `IRON`, `LANTERN`, `METAL`, `NETHERITE_BLOCK`, `NETHERRACK`, `NETHER_ORE`, `POLISHED_DEEPSLATE`, `ROOTED_DIRT`, `SAND`, `SCAFFOLDING`, `STONE`, `TUFF`, `WOOD`, `WOOL` (the line's sound-set type); `soundOf(BlockState)`; `SoundEvent woodPlace()`, `woodHit()`, `woolBreak()`, `metalPlace()`, `lodestonePlace()`, `amethystBlockHit()` | `SoundEvents.HOE_TILL.value()`; the sets are `ResourceKey<BlockSoundSet>` constants of `BlockSoundSets` (`AMETHYST` is `AMETHYST_BLOCK`), `soundOf` is `state.getSounds().orElse(null)` (`null` for a silent block); an event is the set's `BlockSoundCollection` entry, e.g. `SoundEvents.WOOD.placeSound().orElseThrow().value()` | `SoundEvents.HOE_TILL.value()` (a `Holder.Reference`); needed: the sets as the `SoundType` constants of the same names, `soundOf` as `state.getSoundType()`, the events as `SoundEvents.WOOD_PLACE`, `WOOD_HIT`, `WOOL_BREAK`, `METAL_PLACE`, `LODESTONE_PLACE`, `AMETHYST_BLOCK_HIT` | `SoundEvents.HOE_TILL` (a `SoundEvent`); the rest not written yet | MOD-703, MOD-1059 |
| `LineMobs` | `boolean isEnderman(Entity)` | the 26.3 body, unchanged (compiles on 26.4) | `instanceof Enderman` | `instanceof EnderMan` | MOD-818 |
| `FurnaceFuel` | `boolean isFuel(Level, ItemStack)`, `boolean isFuelOrUnknown(@Nullable Level, ItemStack)`, `<T extends BlockEntity & Container> int burnDuration(ServerLevel, T, ItemStack)`, `Item.Properties burnsLikeBamboo(Item.Properties)` | the 26.3 body, unchanged (compiles on 26.4) | the `minecraft:cooking_fuel` component, its `ResolvableInt` resolved through a loot context; `burnsLikeBamboo` declares `cookingFuel(ContextIntProviders.COOKING_TIME_BAMBOO)` | `level.fuelValues().isFuel/burnDuration`; `burnsLikeBamboo` returns the properties unchanged and `FuelValuesMixin` answers 50 ticks for the item | MOD-703, MOD-655 |
| `RightClickTransform` | enum `HOE`, `SHOVEL`; `Item.Properties declare(Item.Properties)`, `InteractionResult apply(UseOnContext)`, `static boolean wouldTill(UseOnContext)` | the 26.3 body, unchanged (compiles on 26.4) | the `minecraft:block_transformer` component | delegation to `Items.DIAMOND_HOE`/`DIAMOND_SHOVEL.useOn`, reading `HoeItem.TILLABLES` | MOD-704 |
| `CriterionPlayer` | `MapCodec<…> FIELD` (the optional `"player"` field of a criterion instance) | the 26.3 body, unchanged (compiles on 26.4) | `LootItemCondition.CODEC.optionalFieldOf("player")`, type `Optional<Holder<LootItemCondition>>` | `EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player")`, type `Optional<ContextAwarePredicate>` | MOD-704 |
| `MobSpawns` | `List<EntityType<?>> typesAt(ServerLevel, MobCategory, BlockPos)`, `String spawnerJson(Identifier, int weight, int minGroup, int maxGroup)` | the 26.3 body, unchanged (compiles on 26.4) | `getMobsAt(level, …)`; group size is one `count` int provider | `getMobsAt(level.getBiome(pos), …)`; group size is `minCount`/`maxCount` | MOD-767 |
| `SignTexts` | `void setFront(SignBlockEntity, List<Component>)` | the 26.3 body, unchanged (compiles on 26.4) | `SignText.EMPTY.asMutable().setLine(..)`, `setText(text.asImmutable(), SignTextSlot.FRONT)` | `new SignText().setMessage(..)`, `setText(text, true)` — no `SignText.Mutable`, no `SignTextSlot` | MOD-799 |
| `LineStructures` | `StructureTemplateManager templates(MinecraftServer)`, `StructureTemplateManager templates(ServerLevel)`, `boolean isValidBiome(Structure.GenerationContext, Structure.GenerationStub)`, `StructureTemplate template(StructureTemplateManager, Identifier)`, `boolean isValid(@Nullable StructureStart)` | the 26.3 bodies for the first three; `template` is `getOrEmpty(id)` (`getOrCreate` is gone; a missing id answers the shared empty template); `isValid` is `start != null && !start.getPieces().isEmpty()` (`StructureStart.INVALID_START` and `isValid()` are gone, the structure manager answers `null`) | `getStructureTemplateManager()`; `context.isValidBiome(stub)`; needed: `template` as `getOrCreate(id)`, `isValid` as `start != null && start.isValid()` | `getStructureManager()`; the private `Structure.isValidBiome` repeated: the noise biome at the stub's start tested by `context.validBiome()`; `template`, `isValid` not written yet | MOD-830, MOD-1059 |
| `LineWorldgen` | `WorldGenLevel level(PlacementContext)`, `int sampleHeight(HeightProvider, RandomSource, ChunkGenerator, LevelHeightAccessor)`, `IntFunction<BlockState> baseColumn(ChunkGenerator, int, int, LevelHeightAccessor, RandomState)`, `BlockState SOLID_TERRAIN` | `context.level()` (a record); `provider.sample(random, VerticalAnchor.Context.from(generator, heightAccessor))`; `getBaseColumn(…)` read through `NoiseColumn` (now in `levelgen`), a solid cell (`NoiseColumn.SOLID`, `null`) reads `SOLID_TERRAIN` (stone) | needed: `context.getLevel()`; `provider.sample(random, new WorldGenerationContext(generator, heightAccessor))`; `getBaseColumn(…).getBlock(y)` — the column holds the default block | not written yet | MOD-1059 |
| `CommandArgs` | `PermissionProviderCheck<CommandSourceStack> everyone()`, `gamemasters()`; `ArgumentType<Integer> integer(int)`, `integer(int, int)`, `ArgumentType<Float> floatArg(float, float)`, `ArgumentType<Long> longArg(long)`, `ArgumentType<String> word()`; `getInteger`, `getFloat`, `getLong`, `getString(CommandContext<?>, String)`; `SuggestionProvider<CommandSourceStack> serverOnly(ServerSuggestions)` | `Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL / LEVEL_GAMEMASTERS)`; Minecraft's wrappers `IntegerArgument`, `FloatArgument`, `LongArgument`, `StringArgument` and their getters (a raw Brigadier type, `requires` predicate or `suggests` lambda throws once the command tree is serialised); `SuggestionProviders.serverOnly(…)` over `SuggestionContext.suggest` | needed: `Commands.hasPermission(Commands.LEVEL_ALL / LEVEL_GAMEMASTERS)`; Brigadier `IntegerArgumentType.integer`, `FloatArgumentType.floatArg`, `LongArgumentType.longArg`, `StringArgumentType.word` and their getters; `serverOnly` as the lambda `(ctx, builder) -> SharedSuggestionProvider.suggest(values.values(ctx.getSource().getServer(), ctx), builder)` | not written yet | MOD-1059 |
| `LineBoats` | `Item boatItem(EntityType<? extends AbstractBoat>, Item.Properties)` | `new BoatItem(props.spawns(type))` — the type travels in `minecraft:entity_data`, as in vanilla `Items.registerBoat`; no `dispensed(…)`, a dispenser drops the mod's chest boats as before | needed: `new BoatItem(type, props)` | not written yet | MOD-1059 |
| `LineDyes` | `int textureColor(DyeColor)` (opaque ARGB) | `CommonColors.TEXTURE_TINT_COLORS.pick(dye)` — `DyeColor.getTextureDiffuseColor()` is gone | needed: `0xFF000000 \| dye.getTextureDiffuseColor()` | not written yet | MOD-1059 |

The field type of `CriterionPlayer.FIELD` is the line's: `SimpleCriterionTrigger.SimpleInstance#player()` fixes
it, so the `player` component of the three triggers' record headers stays a one-line difference.

## `dev.alaindustrial.compat` (neoforge/src/main)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `BonemealEventsNeoForge` | `ReinforcedBonemeal.Verdict check(@Nullable Player, Level, BlockPos, BlockState, ItemStack)` | the 26.3 body, unchanged (compiles on 26.4) | `EventHooks.fireBonemealEvent(…, BonemealSource.INTERACTION, stack)` | `EventHooks.fireBonemealEvent(…, stack)` — no source | MOD-906 |

## `dev.alaindustrial.compat` (forge/src/main)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `BonemealEventsForge` | `ReinforcedBonemeal.Verdict check(@Nullable Player, Level, BlockPos, BlockState, ItemStack)` | Forge is off on the 26.4 line (`forge_on_this_line=false`): not compiled | `ForgeEventFactory.onApplyBonemeal(player, level, pos, state, stack)` (Forge 66) | the same call: Forge 65 has the same `onApplyBonemeal` signature, so the twins are byte-equal today | MOD-962 |

## `dev.alaindustrial.compat.client` (common/src/main)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `Poses` | `void rotate(PoseStack, Quaternionfc)` | the 26.3 body, unchanged (compiles on 26.4) | `poseStack.rotate(q)` | `poseStack.mulPose(q)` | MOD-703 |
| `ModelSubmit` | `<S> void withCrumbling(SubmitNodeCollector, Model<S>, S, PoseStack, int, int, int, SpriteId, SpriteGetter, int, @Nullable CrumblingOverlay)` | the 26.3 body, unchanged (compiles on 26.4) | `submitModel` without the overlay, then `order(1).submitCrumblingOverlay(…)` | `submitModel(…, outlineColor, crumbling)` | MOD-703 |
| `ModelSubmit` | `<S> void textured(SubmitNodeCollector, Model<? super S>, S, PoseStack, Identifier, int, int, int)` | the 26.3 body, unchanged (compiles on 26.4) | `submitModel(…, texture, light, overlay, outlineColor)` | `submitModel(…, outlineColor, null)` — the overload carries a `CrumblingOverlay` | MOD-785 |
| `ModelSubmit` | `<S> void typed(OrderedSubmitNodeCollector, Model<? super S>, S, PoseStack, RenderType, int, int, int)` | the 26.3 body, unchanged (compiles on 26.4) | `submitModel(…, renderType, light, overlay, outlineColor)` | the same call with a trailing `null` crumbling overlay | MOD-767 |
| `Keyboard` | `InputConstants.Type keyMappingType()`, `boolean isDown(int)` | the 26.3 body, unchanged (compiles on 26.4) | `Type.KEYBOARD` (SDL3 scancodes); `InputConstants.isKeyDown(key)` | `Type.KEYSYM` (GLFW keys); `isKeyDown(window, key)` behind a window check | MOD-703 |
| `Links` | `void confirmAndOpen(Minecraft, Screen, String)` | the 26.3 body, unchanged (compiles on 26.4) | `ConfirmLinkScreen(…, URI, …)` and `Blaze3D.openUri(URI)` | `ConfirmLinkScreen(…, String, …)` and `Util.getPlatform().openUri(String)` | MOD-703 |
| `TranslucentTypes` | `RenderType blockSheetNoDepthWrite()` | a copy of vanilla's non-OIT translucent item pipeline (`RenderPipelines.item(new ItemParameters(TRANSLUCENT, null))`, copied whole as a snippet) with depth writes off; the setup takes a stage function: stage `null` answers the copy, every OIT stage vanilla's own translucent item pipeline (no `setOitPipelines` on 26.4) | a copy of `RenderPipelines.ITEM_TRANSLUCENT` (`com.mojang.renderpearl.api.pipeline`) with `DepthStencilState(depthTest, false)`; the setup of vanilla's `itemTranslucent` on the block atlas with `setOitPipelines(RenderPipelines.OIT_ITEM)` | the same copy from `com.mojang.blaze3d.pipeline`; no OIT, the setup sends it to `OutputTarget.ITEM_ENTITY_TARGET` as vanilla's `itemTranslucent` does | MOD-777 |
| `TranslucentTypes` | `List<Object> entityPipelines()` | the copy the class builds; the OIT stages hand vanilla's pipelines over and are not listed | the pipelines the class builds (`com.mojang.renderpearl.api.pipeline.RenderPipeline`), for `IrisPipelines` | the same list (`com.mojang.blaze3d.pipeline.RenderPipeline`) | MOD-1037 |
| `TranslucentTypes` | `RenderType sheetNoDepthWrite(Identifier texture)` | the setup of `blockSheetNoDepthWrite()` (stage function included) on `texture`; the block atlas answers `blockSheetNoDepthWrite()` itself, every other texture one cached type | the pipeline of `blockSheetNoDepthWrite()` with the same setup on `texture`; the block atlas answers `blockSheetNoDepthWrite()` itself, every other texture one cached type | not written yet: the twin follows `blockSheetNoDepthWrite()` of 26.2 on `texture` | MOD-824 (R1-3) |
| `SpecialModelCapture` | `List<Part> capture(BlockState)`; `Part.texture()`, `Part.draw(PoseStack.Pose, VertexConsumer, int, int, int)` | the 26.3 body, unchanged (compiles on 26.4) | `ModelManager.getBlockModelSet().get(state).update(…)` into a `BlockModelRenderState`, `submit` to a recording `SubmitNodeCollector` that keeps the `SpriteId` and `Identifier` overloads of `submitModel` (a bare `RenderType` submission makes the answer empty); `draw` re-poses the model (`setupAnim`) and `renderToBuffer`s it through the sprite's `UvMapping` | not written yet: 26.2's collector and block model set must be checked with javap | MOD-824 (R1-3) |

`TranslucentTypes` reaches the package-private `RenderType.create` through the invoker
`mixin.client.RenderTypeInvoker`, whose target signature is the same on both lines, so the invoker itself is
line-neutral.

## `dev.alaindustrial.gametest.compat` (common/src/gametest)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `GameTestData` | `TestData<Holder<TestEnvironmentDefinition<?>>> of(Holder<…>, Identifier, int, boolean, Rotation, boolean, int)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | the 12-argument `TestData` (with a dimension) | the 11-argument one | MOD-717 |
| `GameTestData` | `Optional<Identifier> dimension(TestData<?>)` (the `"dimension"` of a test instance JSON, the Forge roster pack) | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `Optional.of(data.dimension().identifier())` | `Optional.empty()` — 26.2 test data has no dimension | MOD-962 |
| `FeatureTypes` | `ResourceKey<? extends Registry<?>> registry()` (the registry of worldgen feature types) | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `Registries.FEATURE_TYPE` | `Registries.FEATURE` | MOD-962 |
| `InMemoryPacks` | `abstract static class Base(PackLocationInfo)` (base of a pack held in memory), `Pack.ResourcesSupplier supplier(PackResources)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `Base extends AbstractPackMetadataResources implements PackResources`; the supplier answers `openMetadata` with the pack and `openResources` with `Stream.of(pack)` | `Base extends AbstractPackResources implements PackResources`; the supplier answers `openPrimary` and `openFull` with the pack | MOD-962 |
| `FeaturePlacement` | `boolean place(ServerLevel, Identifier, RandomSource, BlockPos)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | a configured `Feature` from `Registries.FEATURE` | a `ConfiguredFeature` from `Registries.CONFIGURED_FEATURE` | MOD-704 |
| `SiteBiome` | `void fill(ServerLevel, ChunkAccess, Holder<Biome>)` | `fillBiomes(resolver)` — `fillBiomesFromNoise` is gone; the resolver's method is `getBiome(x, y, z)` (as vanilla `FillBiomeCommand`) | `fillBiomesFromNoise(resolver)` | `fillBiomesFromNoise(resolver, Climate.Sampler)` | MOD-704 |
| `LineBlockFacts` | `String pushIntent(BlockState)`, `boolean washedAwayByLine(Block)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | the 26.3 push reactions; membership of `#minecraft:washed_away_by_fluids` | the 26.2 push reactions; the `forceSolidOff` flag of the block's properties | MOD-703 |
| `UseResults` | `boolean isSwingSuccess(InteractionResult)`, `boolean isNoSwingConsume(InteractionResult)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | a `Success` with swing source `PREDICTED` / `NONE` | swing source `CLIENT` / `NONE` | MOD-703 |
| `LineShovelFacts` | `boolean dousesLitCampfire(Direction, boolean)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `!sneaking`: the campfire douses by the `#minecraft:douses_campfires` tag (NeoForge: `SHOVEL_DOUSE`, by the same tag) from any face, and a sneaking click skips the block | `face != DOWN`: `ShovelItem.useOn` answers `PASS` for `DOWN` first and ignores sneaking | MOD-744 |
| `TownTerrain` | `RandomState randomState(RegistryAccess, Holder<NoiseGeneratorSettings>, long)`, `Climate.Sampler climate(RandomState)`, `Holder<Biome> noiseBiome(BiomeSource, Climate.Sampler, int, int, int)`, `StructureStart generate(ServerLevel, Holder<Structure>, ChunkGenerator, BiomeSource, Climate.Sampler, RandomState, long, ChunkPos)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `RandomState.create(noises, seed, settings)`; `createClimateSampler(SamplerContext.EMPTY_UNCACHED)`; `createResolver(sampler).getNoiseBiome(x, y, z)`; `generate` with the sampler | `RandomState.create(settings, noises, seed)`; `randomState.sampler()`; `getNoiseBiome(x, y, z, sampler)`; `generate` without it | MOD-830 |
| `StubPlants` | `BonemealableBlock rolling(double, AtomicInteger)` — a stand-in foreign plant, not a block | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | the bone-meal trio overridden with `BonemealSource` | the trio without a source | MOD-906 |

## `dev.alaindustrial.compat` (fabric/src/gametest, the L3 lane)

| Facade | Signature | 26.4 body | 26.3 body | 26.2 body | Task |
|---|---|---|---|---|---|
| `L3Chunks` | `void waitRender(TestSingleplayerContext)` | the 26.3 body, source unchanged; its 26.4 check belongs to the test lanes' migration (MOD-1059) | `getConnection().waitForChunksRender()` | `getClientLevel().waitForChunksRender()` | MOD-703 |

## What is not a facade

- An override whose signature is the line's (the bone-meal trio in `TrellisBlock`/`KokSagyzBlock`,
  `KokSagyzRootBlock.playerDestroy`), a `codec()` of a block with a vanilla parent other than `BaseEntityBlock`,
  `LegacyBlockStates`, the line's mixins, the worldgen `Feature` adapters (the algorithm is in the line-neutral
  `*Placer`) — documented seams in `docs/BRANCHES.md` and `docs/standards/line_seam_baseline.json`.
- `LineOnlyScenarios`: scenarios of one line, the same class name with a different content.
