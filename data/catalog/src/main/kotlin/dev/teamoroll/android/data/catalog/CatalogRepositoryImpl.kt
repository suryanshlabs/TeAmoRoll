package dev.teamoroll.android.data.catalog

import androidx.room.withTransaction
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.database.AnimeAliasEntity
import dev.teamoroll.android.core.database.AnimeDao
import dev.teamoroll.android.core.database.AnimeEntity
import dev.teamoroll.android.core.database.AnimeRelationEntity
import dev.teamoroll.android.core.database.EpisodeEntity
import dev.teamoroll.android.core.database.PreferenceDao
import dev.teamoroll.android.core.database.ProviderMappingEntity
import dev.teamoroll.android.core.database.TeAmoDatabase
import dev.teamoroll.android.core.database.UserPreferenceEntity
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.AnimeDetail
import dev.teamoroll.android.core.model.AnimePage
import dev.teamoroll.android.core.model.AnimeRelation
import dev.teamoroll.android.core.model.AnimeSource
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.model.Episode
import dev.teamoroll.android.core.model.Genre
import dev.teamoroll.android.core.model.HomeContent
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.catalog.AnimeIdentityResolver
import dev.teamoroll.android.domain.catalog.AnimeMetadataProvider
import dev.teamoroll.android.domain.catalog.AnimeMetadataProviderRegistry
import dev.teamoroll.android.domain.catalog.CanonicalCandidate
import dev.teamoroll.android.domain.catalog.CatalogAggregator
import dev.teamoroll.android.domain.catalog.CatalogFormat
import dev.teamoroll.android.domain.catalog.CatalogProviderIds
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.CatalogSourceSelection
import dev.teamoroll.android.domain.catalog.IdentityCandidateSet
import dev.teamoroll.android.domain.catalog.IdentityMatch
import dev.teamoroll.android.domain.catalog.MetadataException
import dev.teamoroll.android.domain.catalog.ProviderAnime
import dev.teamoroll.android.domain.catalog.ProviderDetail
import dev.teamoroll.android.domain.catalog.ProviderEpisode
import dev.teamoroll.android.domain.catalog.ProviderHealth
import dev.teamoroll.android.domain.catalog.ProviderInfo
import dev.teamoroll.android.domain.catalog.ProviderPage
import dev.teamoroll.android.domain.catalog.ProviderRelation
import dev.teamoroll.android.domain.catalog.ProviderSearchOutcome
import dev.teamoroll.android.domain.catalog.mergeProviderDetails
import dev.teamoroll.android.domain.storage.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val registry: AnimeMetadataProviderRegistry,
    private val database: TeAmoDatabase,
    private val animeDao: AnimeDao,
    private val preferenceDao: PreferenceDao,
    private val settingsRepository: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) : CatalogRepository {

    private val canonicalMutex = Mutex()
    private val homeCache = AtomicReference<Pair<String, Pair<Long, HomeContent>>?>(null)
    private val genresCache = AtomicReference<Pair<String, List<String>>?>(null)
    private val providerHealth = MutableStateFlow<Map<String, String>>(emptyMap())

    override val metadataSourceName: String
        get() = registry.infos().joinToString(" + ") { it.displayName }

    override fun providers(): List<ProviderInfo> =
        registry.infos() + ProviderInfo(
            id = CatalogProviderIds.JIKAN,
            displayName = "Jikan (not available)",
            attribution = "Unofficial MyAnimeList API",
            enabled = false,
            defaultEnabled = false,
            available = false,
            note = "The public Jikan API was discontinued on 1 October 2026. TeAmoRoll does not call it. The generic provider interface is kept for a future documented service.",
            termsUrl = "https://jikan.moe/",
            websiteUrl = "https://jikan.moe/",
        )

    override fun observeEnabledProviders(): Flow<List<ProviderInfo>> =
        settingsRepository.settings.map { settings ->
            activeProviders(settings).map { it.info }
        }

    override fun observeProviderHealth(): Flow<Map<String, String>> = providerHealth

    private fun recordHealth(succeeded: Collection<String>, failed: Map<String, String>) {
        providerHealth.update { previous -> ProviderHealth.record(previous, succeeded, failed) }
    }

    private fun errorMessage(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName

    override suspend fun home(forceRefresh: Boolean): Result<HomeContent> = withContext(io) {
        runCatching {
            val settings = settingsRepository.settings.first()
            val providers = activeProviders(settings)
            if (providers.isEmpty()) {
                throw MetadataException("No metadata library is enabled. Open Settings > Manage sources.")
            }
            val provider = providers.first()
            val cacheKey = provider.info.id
            val now = System.currentTimeMillis()
            val cached = homeCache.get()?.takeIf { it.first == cacheKey }?.second
            if (!forceRefresh && cached != null && now - cached.first < HOME_TTL_MS) {
                return@runCatching cached.second
            }
            try {
                val remote = provider.home()
                recordHealth(listOf(provider.info.id), emptyMap())
                val all = listOf(remote.featured, remote.trending, remote.popular, remote.recent)
                val mapped = canonicalizeAll(provider.info, all)
                fun mapList(list: List<ProviderAnime>, requireFormat: Boolean = false): List<Anime> =
                    list.asSequence()
                        .filter { !requireFormat || it.format != null }
                        .mapNotNull { mapped[it.providerEntryId] }
                        .distinctBy { it.id }
                        .toList()

                val content = HomeContent(
                    featured = mapList(remote.featured, requireFormat = true).take(6),
                    trending = mapList(remote.trending, requireFormat = true).take(12),
                    popular = mapList(remote.popular, requireFormat = true).take(12),
                    recent = mapList(remote.recent, requireFormat = true).take(12),
                    genres = remote.genres.map { Genre(it) },
                    metadataSource = provider.info.attribution,
                    fromCache = false,
                )
                if (remote.genres.isNotEmpty()) genresCache.set(cacheKey to remote.genres)
                homeCache.set(cacheKey to (now to content))
                preferenceDao.put(UserPreferenceEntity(KEY_LAST_HOME_REFRESH, now.toString()))
                preferenceDao.put(UserPreferenceEntity(KEY_PROVIDER, provider.info.id))
                content
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                recordHealth(emptyList(), mapOf(provider.info.id to errorMessage(e)))
                Diagnostics.error(
                    category = DiagnosticCategory.SOURCES,
                    component = "CatalogRepositoryImpl",
                    code = "CATALOG_HOME_FAILED",
                    message = "Home feed failed for ${provider.info.displayName}.",
                    throwable = e,
                )
                cached?.second?.copy(fromCache = true) ?: buildOfflineHome() ?: throw e
            }
        }
    }

    override suspend fun search(
        query: String,
        page: Int,
        genres: Set<String>,
        format: CatalogFormat,
        year: Int?,
        sort: CatalogSort,
        sourceId: String?,
    ): Result<AnimePage> = withContext(io) {
        runCatching {
            val safePage = page.coerceAtLeast(1)
            val settings = settingsRepository.settings.first()
            val infos = registry.infos()
            CatalogSourceSelection.rejectionMessage(infos, settings.enabledMetadataProviders, sourceId)?.let { message ->
                throw MetadataException(message)
            }
            val selected = CatalogSourceSelection
                .eligible(infos, settings.enabledMetadataProviders, sourceId)
                .mapNotNull { info -> registry.byId(info.id) }
            if (selected.isEmpty()) {
                throw MetadataException("No metadata library is enabled. Open Settings > Manage sources.")
            }
            val outcomes = supervisorScope {
                selected.map { provider ->
                    async {
                        val result = timed {
                            provider.search(
                                query = query.trim(),
                                page = safePage,
                                perPage = PAGE_SIZE,
                                genres = genres.toList(),
                                format = format.apiValue,
                                year = year,
                                sort = sort,
                            )
                        }
                        ProviderSearchOutcome(provider.info, result)
                    }
                }.awaitAll()
            }
            // If the user turns a provider off while a request is running, ignore
            // that provider's late result instead of showing results from a disabled source.
            val stillEnabled = settingsRepository.settings.first().enabledMetadataProviders
            val activeOutcomes = outcomes.filter { it.provider.id in stillEnabled }
            if (activeOutcomes.isEmpty()) {
                throw MetadataException("No metadata library is enabled. Open Settings > Manage sources.")
            }
            val merged = CatalogAggregator.merge(activeOutcomes, safePage)
            recordHealth(merged.succeededProviderIds, merged.failedProviders)
            if (merged.succeededProviderIds.isEmpty()) {
                if (safePage == 1) {
                    offlineSearch(query, genres, format, year)?.let { offline ->
                        return@runCatching offline.copy(providerErrors = merged.failedProviders)
                    }
                }
                Diagnostics.error(
                    category = DiagnosticCategory.SOURCES,
                    component = "CatalogRepositoryImpl",
                    code = "CATALOG_SEARCH_FAILED",
                    message = "Catalogue search failed for all enabled sources (page $safePage).",
                )
                val firstError = outcomes.firstNotNullOfOrNull { it.result.exceptionOrNull() }
                throw firstError ?: MetadataException("All metadata libraries failed to respond. Try again.")
            }
            val items = merged.hits.mapNotNull { hit ->
                val providerInfo = registry.byId(hit.primary.id)?.info ?: return@mapNotNull null
                val canonicalId = canonicalize(
                    providerInfo = providerInfo,
                    remote = hit.anime,
                    preferredCanonicalId = null,
                    extraSources = hit.sources,
                )
                hit.anime.toAnime(canonicalId, providerInfo, hit.sources)
            }.distinctBy { it.id }
            AnimePage(
                items = items,
                page = merged.page,
                hasNextPage = merged.hasNextPage,
                providerErrors = merged.failedProviders,
            )
        }.also { result ->
            // Never turn coroutine cancellation into a user-visible search error.
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
        }
    }

    override suspend fun details(animeId: Long, forceRefresh: Boolean): Result<AnimeDetail> = withContext(io) {
        runCatching {
            val cachedEntity = animeDao.getAnime(animeId)
            val cachedDetail = cachedEntity?.let { buildDetail(it) }
            val fresh = cachedEntity != null &&
                System.currentTimeMillis() - cachedEntity.updatedAt < DETAIL_TTL_MS
            if (!forceRefresh && fresh && cachedDetail != null) {
                return@runCatching cachedDetail
            }
            try {
                val settings = settingsRepository.settings.first()
                val enabled = activeProviders(settings)
                if (enabled.isEmpty()) {
                    if (cachedDetail != null) return@runCatching cachedDetail
                    throw MetadataException("No metadata library is enabled. Open Settings > Manage sources.")
                }
                val mappings = animeDao.getAllMappings().filter { it.animeId == animeId }
                val mappedProviderIds = mappings.map { it.providerId }.toSet()
                val targets = enabled.filter { it.info.id in mappedProviderIds }
                val fetched = supervisorScope {
                    targets.map { provider ->
                        val entryId = mappings.first { it.providerId == provider.info.id }.providerEntryId
                        async { provider.info to timed { provider.details(entryId) } }
                    }.awaitAll()
                }
                val successes = fetched.mapNotNull { (info, result) ->
                    result.getOrNull()?.let { info to it }
                }
                if (successes.isEmpty()) {
                    if (cachedDetail != null) return@runCatching cachedDetail
                    val firstError = fetched.firstNotNullOfOrNull { it.second.exceptionOrNull() }
                    throw firstError ?: MetadataException("The enabled metadata library has no details for this anime.")
                }

                val primaryInfo = successes.first().first
                var mergedDetail: ProviderDetail = successes.first().second
                var bestEpisodes: List<ProviderEpisode> = mergedDetail.episodes
                val relationEntries = mutableListOf<Pair<ProviderInfo, ProviderRelation>>()
                val sourceEntries = linkedMapOf<String, AnimeSource>()
                successfulSources(mappings, enabled, primaryInfo, successes).forEach { source ->
                    sourceEntries[source.providerId] = source
                }
                successes.forEachIndexed { index, (info, detail) ->
                    if (index > 0) mergedDetail = mergeProviderDetails(mergedDetail, detail)
                    if (detail.episodes.size > bestEpisodes.size) bestEpisodes = detail.episodes
                    detail.relations.forEach { relationEntries += info to it }
                }
                val canonicalId = canonicalize(
                    providerInfo = primaryInfo,
                    remote = mergedDetail.anime,
                    preferredCanonicalId = animeId.takeIf { cachedEntity != null },
                    extraSources = sourceEntries.values.toList(),
                    preferIncoming = true,
                )
                // Make sure every fetched provider has an explicit mapping.
                val now = System.currentTimeMillis()
                animeDao.insertMappings(
                    successes.mapIndexed { index, (info, _) ->
                        val entryId = mappings.firstOrNull { it.providerId == info.id }?.providerEntryId
                            ?: mergedDetail.anime.providerEntryId
                        ProviderMappingEntity(
                            providerId = info.id,
                            providerEntryId = entryId,
                            animeId = canonicalId,
                            confidence = if (index == 0) 1.0 else 0.95,
                            updatedAt = now,
                        )
                    },
                )
                database.withTransaction {
                    animeDao.clearRelations(canonicalId)
                    animeDao.clearEpisodes(canonicalId)
                    val uniqueRelations = relationEntries
                        .distinctBy { (info, relation) ->
                            Triple(info.id, relation.relationType.uppercase(), relation.providerEntryId)
                        }
                        .map { (info, relation) ->
                            AnimeRelationEntity(
                                animeId = canonicalId,
                                relationType = relation.relationType,
                                relatedProviderEntryId = "${info.id}:${relation.providerEntryId}",
                                relatedTitle = relation.title,
                                relatedFormat = relation.format,
                                relatedYear = relation.year,
                            )
                        }
                    if (uniqueRelations.isNotEmpty()) animeDao.insertRelations(uniqueRelations)
                    if (bestEpisodes.isNotEmpty()) {
                        animeDao.insertEpisodes(
                            bestEpisodes.map {
                                EpisodeEntity(
                                    animeId = canonicalId,
                                    number = it.number,
                                    title = it.title,
                                    thumbnailUrl = it.thumbnailUrl,
                                )
                            },
                        )
                    }
                }
                val entity = animeDao.getAnime(canonicalId)
                    ?: throw MetadataException("Anime details could not be saved")
                buildDetail(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Diagnostics.error(
                    category = DiagnosticCategory.SOURCES,
                    component = "CatalogRepositoryImpl",
                    code = "CATALOG_DETAILS_FAILED",
                    message = "Anime details could not be loaded or refreshed.",
                    throwable = e,
                )
                if (cachedDetail != null) cachedDetail else throw e
            }
        }
    }

    override suspend fun genres(): Result<List<Genre>> = withContext(io) {
        runCatching {
            val settings = settingsRepository.settings.first()
            val active = activeProviders(settings)
            if (active.isEmpty()) {
                throw MetadataException("No metadata library is enabled. Open Settings > Manage sources.")
            }
            val key = active.joinToString(",") { it.info.id }
            genresCache.get()?.takeIf { it.first == key && it.second.isNotEmpty() }?.let { cached ->
                return@runCatching cached.second.map { Genre(it) }
            }
            val outcomes = supervisorScope {
                active.map { provider -> async { timed { provider.genres() } } }.awaitAll()
            }
            val merged = outcomes.mapNotNull { it.getOrNull() }.flatten().distinct()
            if (merged.isNotEmpty()) {
                genresCache.set(key to merged)
                return@runCatching merged.map { Genre(it) }
            }
            val offline = animeDao.getAllAnime()
                .flatMap { it.genres }
                .groupingBy { it }
                .eachCount()
                .map { (name, count) -> Genre(name, count) }
                .sortedByDescending { it.count ?: 0 }
            if (offline.isNotEmpty()) offline else {
                throw outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: MetadataException("Genres are not available right now.")
            }
        }
    }

    override suspend fun suggestions(prefix: String, limit: Int): List<String> = withContext(io) {
        val normalized = AnimeIdentityResolver.normalizeTitle(prefix)
        if (normalized.isBlank()) return@withContext emptyList()
        animeDao.suggestTitles(prefix = normalized, limit = limit.coerceIn(1, 20))
            .distinctBy { it.lowercase() }
            .take(limit)
    }

    override suspend fun cachedAnime(animeId: Long): Anime? = withContext(io) {
        animeDao.getAnime(animeId)?.let { entity ->
            entity.toDomain(sourcesFor(entity.id))
        }
    }

    // ---------------------------------------------------------------------
    // Provider selection + parallel timeouts
    // ---------------------------------------------------------------------

    private fun activeProviders(settings: UserSettings): List<AnimeMetadataProvider> =
        registry.active(settings.enabledMetadataProviders)

    private suspend fun <T> timed(
        timeoutMs: Long = PROVIDER_TIMEOUT_MS,
        block: suspend () -> T,
    ): Result<T> = try {
        val value = withTimeoutOrNull(timeoutMs) { block() }
        if (value == null) {
            Diagnostics.warn(
                category = DiagnosticCategory.NETWORK,
                component = "CatalogRepositoryImpl",
                code = "PROVIDER_TIMEOUT",
                message = "A metadata provider timed out after ${timeoutMs} ms.",
            )
            Result.failure(MetadataException("The library took too long to respond."))
        } else {
            Result.success(value)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---------------------------------------------------------------------
    // Canonical identity + caching
    // ---------------------------------------------------------------------

    private suspend fun canonicalizeAll(
        providerInfo: ProviderInfo,
        lists: List<List<ProviderAnime>>,
    ): Map<String, Anime> {
        val result = LinkedHashMap<String, Anime>()
        for (list in lists) {
            for (remote in list) {
                if (result.containsKey(remote.providerEntryId)) continue
                val canonicalId = canonicalize(providerInfo, remote)
                val sources = listOf(
                    AnimeSource(
                        providerId = providerInfo.id,
                        providerName = providerInfo.displayName,
                        providerEntryId = remote.providerEntryId,
                        attribution = providerInfo.attribution,
                    ),
                )
                result[remote.providerEntryId] = remote.toAnime(canonicalId, providerInfo, sources)
            }
        }
        return result
    }

    /**
     * Resolves a remote record to one canonical row using the identity rules in
     * [AnimeIdentityResolver], then stores the record, all provider mappings and
     * aliases. Existing fields are filled, never wiped, unless [preferIncoming]
     * is set for a details refresh.
     */
    private suspend fun canonicalize(
        providerInfo: ProviderInfo,
        remote: ProviderAnime,
        preferredCanonicalId: Long? = null,
        extraSources: List<AnimeSource> = emptyList(),
        preferIncoming: Boolean = false,
    ): Long = canonicalMutex.withLock {
        val now = System.currentTimeMillis()
        val mappings = animeDao.getAllMappings()
        val allAnime = animeDao.getAllAnime()
        val aliasByAnime = animeDao.getAllAliases().groupBy { it.animeId }
        val candidates = allAnime.map { entity ->
            val titles = buildList {
                add(entity.romajiTitle)
                entity.englishTitle?.let(::add)
                entity.nativeTitle?.let(::add)
                addAll(aliasByAnime[entity.id].orEmpty().map { it.alias })
            }.filter { it.isNotBlank() }
            CanonicalCandidate(
                id = entity.id,
                providerId = entity.providerId,
                providerEntryId = entity.providerEntryId,
                titles = titles,
                normalizedTitles = titles.map(AnimeIdentityResolver::normalizeTitle)
                    .filter { it.isNotBlank() }
                    .toSet(),
                year = entity.seasonYear,
                format = entity.format,
                episodeCount = entity.episodeCount,
            )
        }
        val mappingIndex = mappings.associate { "${it.providerId}:${it.providerEntryId}" to it.animeId }
        val match = AnimeIdentityResolver.resolve(
            providerId = providerInfo.id,
            remote = remote,
            existing = IdentityCandidateSet(mappingIndex, candidates),
            preferredCanonicalId = preferredCanonicalId?.takeIf { id -> allAnime.any { it.id == id } },
        )
        val canonicalId: Long
        val confidence: Double
        when (match) {
            is IdentityMatch.Existing -> {
                canonicalId = match.canonicalId
                confidence = match.confidence
            }
            IdentityMatch.New -> {
                val numericCandidate = remote.providerEntryId.toLongOrNull()?.takeIf { it > 0L }
                val holder = numericCandidate?.let { candidate -> allAnime.firstOrNull { it.id == candidate } }
                // Numeric IDs from different providers can collide (Tenrai/MAL and
                // Kitsu both use numbers). Reuse the number only when it is free or
                // already belongs to the same provider entry; otherwise allocate a
                // new local key and keep the provider ID in the mapping table.
                val candidateIsSafe = numericCandidate != null && (
                    holder == null ||
                        (holder.providerId == providerInfo.id && holder.providerEntryId == remote.providerEntryId)
                    )
                canonicalId = if (candidateIsSafe) {
                    numericCandidate!!
                } else {
                    (allAnime.maxOfOrNull { it.id } ?: 0L) + 1L
                }
                confidence = 1.0
            }
        }

        val existingEntity = allAnime.firstOrNull { it.id == canonicalId }
        val incoming = AnimeEntity(
            id = canonicalId,
            providerId = existingEntity?.providerId ?: providerInfo.id,
            providerEntryId = existingEntity?.providerEntryId ?: remote.providerEntryId,
            romajiTitle = remote.title.romaji,
            englishTitle = remote.title.english,
            nativeTitle = remote.title.native,
            normalizedTitle = AnimeIdentityResolver.normalizeTitle(remote.title.romaji)
                .ifBlank { AnimeIdentityResolver.normalizeTitle(remote.title.display) },
            synopsis = remote.synopsis,
            posterUrl = remote.posterUrl,
            bannerUrl = remote.bannerUrl,
            genres = remote.genres,
            averageScore = remote.averageScore,
            episodeCount = remote.episodeCount,
            durationMinutes = remote.durationMinutes,
            status = remote.status,
            season = remote.season,
            seasonYear = remote.seasonYear,
            format = remote.format,
            studios = remote.studios,
            streamingLinks = remote.externalLinks,
            updatedAt = now,
        )
        val entity = if (existingEntity == null) {
            incoming
        } else {
            mergeEntity(existingEntity, incoming, preferIncoming)
        }
        animeDao.upsertAnime(entity)

        val mappingRows = mutableListOf(
            ProviderMappingEntity(
                providerId = providerInfo.id,
                providerEntryId = remote.providerEntryId,
                animeId = canonicalId,
                confidence = confidence,
                updatedAt = now,
            ),
        )
        extraSources.forEach { source ->
            if (source.providerId != providerInfo.id) {
                mappingRows += ProviderMappingEntity(
                    providerId = source.providerId,
                    providerEntryId = source.providerEntryId,
                    animeId = canonicalId,
                    confidence = 0.95,
                    updatedAt = now,
                )
            }
        }
        animeDao.insertMappings(mappingRows)

        val aliases = buildList {
            addAll(remote.alternativeTitles)
            remote.title.english?.let(::add)
            remote.title.native?.let(::add)
        }.filter { it.isNotBlank() }
            .map { it to AnimeIdentityResolver.normalizeTitle(it) }
            .filter { it.second.isNotBlank() && it.second != entity.normalizedTitle }
            .distinctBy { it.second }
            .map { (alias, normalized) -> AnimeAliasEntity(canonicalId, alias, normalized) }
        if (aliases.isNotEmpty()) animeDao.insertAliases(aliases)
        canonicalId
    }

    private fun mergeEntity(existing: AnimeEntity, incoming: AnimeEntity, preferIncoming: Boolean): AnimeEntity {
        fun pick(current: String?, next: String?): String? =
            if (preferIncoming) next?.takeIf { it.isNotBlank() } ?: current else current?.takeIf { it.isNotBlank() } ?: next
        val romaji = pick(existing.romajiTitle, incoming.romajiTitle) ?: existing.romajiTitle
        val english = pick(existing.englishTitle, incoming.englishTitle)
        val native = pick(existing.nativeTitle, incoming.nativeTitle)
        val synopsis = pick(existing.synopsis, incoming.synopsis) ?: ""
        return existing.copy(
            romajiTitle = romaji,
            englishTitle = english,
            nativeTitle = native,
            normalizedTitle = AnimeIdentityResolver.normalizeTitle(romaji)
                .ifBlank { AnimeIdentityResolver.normalizeTitle(english.orEmpty()) },
            synopsis = synopsis,
            posterUrl = pick(existing.posterUrl, incoming.posterUrl),
            bannerUrl = pick(existing.bannerUrl, incoming.bannerUrl),
            genres = (existing.genres + incoming.genres).filter { it.isNotBlank() }.distinct(),
            averageScore = if (preferIncoming) incoming.averageScore ?: existing.averageScore else existing.averageScore ?: incoming.averageScore,
            episodeCount = if (preferIncoming) incoming.episodeCount ?: existing.episodeCount else existing.episodeCount ?: incoming.episodeCount,
            durationMinutes = if (preferIncoming) incoming.durationMinutes ?: existing.durationMinutes else existing.durationMinutes ?: incoming.durationMinutes,
            status = pick(existing.status, incoming.status),
            season = pick(existing.season, incoming.season),
            seasonYear = if (preferIncoming) incoming.seasonYear ?: existing.seasonYear else existing.seasonYear ?: incoming.seasonYear,
            format = pick(existing.format, incoming.format),
            studios = (existing.studios + incoming.studios).filter { it.isNotBlank() }.distinct(),
            streamingLinks = (existing.streamingLinks + incoming.streamingLinks)
                .distinctBy { it.url.trim().lowercase() },
            updatedAt = System.currentTimeMillis(),
        )
    }

    private suspend fun sourcesFor(animeId: Long): List<AnimeSource> =
        animeDao.getAllMappings()
            .filter { it.animeId == animeId }
            .map { mapping ->
                val info = registry.byId(mapping.providerId)?.info
                AnimeSource(
                    providerId = mapping.providerId,
                    providerName = info?.displayName ?: mapping.providerId,
                    providerEntryId = mapping.providerEntryId,
                    attribution = info?.attribution.orEmpty(),
                )
            }

    private suspend fun successfulSources(
        mappings: List<ProviderMappingEntity>,
        enabled: List<AnimeMetadataProvider>,
        primaryInfo: ProviderInfo,
        successes: List<Pair<ProviderInfo, ProviderDetail>>,
    ): List<AnimeSource> {
        val result = linkedMapOf<String, AnimeSource>()
        mappings.forEach { mapping ->
            val info = registry.byId(mapping.providerId)?.info
            if (info == null || !info.available) return@forEach
            if (mapping.providerId in enabled.map { it.info.id } || mapping.providerId == primaryInfo.id) {
                result[mapping.providerId] = AnimeSource(
                    providerId = mapping.providerId,
                    providerName = info.displayName,
                    providerEntryId = mapping.providerEntryId,
                    attribution = info.attribution,
                )
            }
        }
        successes.forEach { (info, detail) ->
            result.putIfAbsent(
                info.id,
                AnimeSource(
                    providerId = info.id,
                    providerName = info.displayName,
                    providerEntryId = detail.anime.providerEntryId,
                    attribution = info.attribution,
                ),
            )
        }
        return result.values.toList()
    }

    private suspend fun buildDetail(entity: AnimeEntity): AnimeDetail {
        val allMappings = animeDao.getAllMappings()
        val mappings = allMappings.filter { it.animeId == entity.id }
        val sources = mappings.map { mapping ->
            val info = registry.byId(mapping.providerId)?.info
            AnimeSource(
                providerId = mapping.providerId,
                providerName = info?.displayName ?: mapping.providerId,
                providerEntryId = mapping.providerEntryId,
                attribution = info?.attribution.orEmpty(),
            )
        }
        val relationTargets = allMappings.associateBy { "${it.providerId}:${it.providerEntryId}" }
        val relations = animeDao.getRelations(entity.id)
        val episodes = animeDao.getEpisodes(entity.id)
        val attribution = sources.map { it.attribution }.filter { it.isNotBlank() }.distinct()
            .joinToString(" ")
            .ifBlank { "Metadata sources are not available." }
        return AnimeDetail(
            anime = entity.toDomain(sources),
            relations = relations.map { relation ->
                val composite = relationTargets[relation.relatedProviderEntryId]
                val entryId = relation.relatedProviderEntryId.substringAfter(':')
                val relatedId = composite?.animeId
                    ?: mappings.firstOrNull { it.providerEntryId == entryId }?.animeId
                AnimeRelation(
                    relationType = relation.relationType,
                    relatedAnimeId = relatedId,
                    relatedProviderEntryId = entryId,
                    title = relation.relatedTitle,
                    format = relation.relatedFormat,
                    year = relation.relatedYear,
                )
            },
            episodes = episodes.map {
                Episode(animeId = entity.id, number = it.number, title = it.title, thumbnailUrl = it.thumbnailUrl)
            },
            metadataSource = attribution,
            sources = sources,
        )
    }

    private suspend fun buildOfflineHome(): HomeContent? {
        val all = animeDao.getAllAnime()
        if (all.isEmpty()) return null
        val mappingsByAnime = animeDao.getAllMappings().groupBy { it.animeId }
        val domain = all.map { entity -> entity.toDomain(sourcesFromMappings(mappingsByAnime[entity.id].orEmpty())) }
        val byScore = domain.sortedByDescending { it.averageScore ?: 0 }
        val byRecent = domain.sortedByDescending { it.seasonYear ?: 0 }
        val genres = domain.flatMap { it.genres }
            .groupingBy { it }
            .eachCount()
            .map { (name, count) -> Genre(name, count) }
            .sortedByDescending { it.count ?: 0 }
        return HomeContent(
            featured = byScore.take(6),
            trending = all.sortedByDescending { it.updatedAt }.take(12).map { it.toDomain() },
            popular = byScore.take(12),
            recent = byRecent.take(12),
            genres = genres,
            metadataSource = "Saved metadata (offline)",
            fromCache = true,
        )
    }

    /** Local-only search used when every metadata service is unreachable. */
    private suspend fun offlineSearch(
        query: String,
        genres: Set<String>,
        format: CatalogFormat,
        year: Int?,
    ): AnimePage? {
        val all = animeDao.getAllAnime()
        if (all.isEmpty()) return null
        val mappingsByAnime = animeDao.getAllMappings().groupBy { it.animeId }
        val tokens = AnimeIdentityResolver.normalizeTitle(query).split(' ').filter { it.isNotBlank() }
        val formatValue = format.apiValue
        val filtered = all.asSequence()
            .filter { entity ->
                val haystack = listOfNotNull(
                    entity.romajiTitle,
                    entity.englishTitle,
                    entity.nativeTitle,
                ).joinToString(" ") { AnimeIdentityResolver.normalizeTitle(it) }
                tokens.all { haystack.contains(it) }
            }
            .filter { entity ->
                genres.isEmpty() || entity.genres.map { it.lowercase() }.containsAll(genres.map { it.lowercase() })
            }
            .filter { entity -> formatValue == null || entity.format.equals(formatValue, ignoreCase = true) }
            .filter { entity -> year == null || entity.seasonYear == year }
            .sortedByDescending { it.averageScore ?: 0 }
            .map { entity ->
                entity.toDomain(sourcesFromMappings(mappingsByAnime[entity.id].orEmpty()))
            }
            .toList()
        return AnimePage(items = filtered, page = 1, hasNextPage = false)
    }

    private fun sourcesFromMappings(mappings: List<ProviderMappingEntity>): List<AnimeSource> =
        mappings.map { mapping ->
            val info = registry.byId(mapping.providerId)?.info
            AnimeSource(
                providerId = mapping.providerId,
                providerName = info?.displayName ?: mapping.providerId,
                providerEntryId = mapping.providerEntryId,
                attribution = info?.attribution.orEmpty(),
            )
        }

    private fun AnimeEntity.toDomain(sources: List<AnimeSource> = emptyList()): Anime = Anime(
        id = id,
        providerId = providerId,
        providerEntryId = providerEntryId,
        title = AnimeTitle(romaji = romajiTitle, english = englishTitle, native = nativeTitle),
        synopsis = synopsis,
        posterUrl = posterUrl,
        bannerUrl = bannerUrl,
        genres = genres,
        averageScore = averageScore,
        episodeCount = episodeCount,
        durationMinutes = durationMinutes,
        status = status,
        season = season,
        seasonYear = seasonYear,
        format = format,
        studios = studios,
        externalLinks = streamingLinks,
        sources = sources,
    )

    private fun ProviderAnime.toAnime(
        id: Long,
        providerInfo: ProviderInfo,
        sources: List<AnimeSource> = emptyList(),
    ): Anime = Anime(
        id = id,
        providerId = providerInfo.id,
        providerEntryId = providerEntryId,
        title = title,
        alternativeTitles = alternativeTitles,
        synopsis = synopsis,
        posterUrl = posterUrl,
        bannerUrl = bannerUrl,
        genres = genres,
        averageScore = averageScore,
        episodeCount = episodeCount,
        durationMinutes = durationMinutes,
        status = status,
        season = season,
        seasonYear = seasonYear,
        format = format,
        studios = studios,
        externalLinks = externalLinks,
        sources = sources.ifEmpty {
            listOf(
                AnimeSource(
                    providerId = providerInfo.id,
                    providerName = providerInfo.displayName,
                    providerEntryId = providerEntryId,
                    attribution = providerInfo.attribution,
                ),
            )
        },
    )

    companion object {
        const val PAGE_SIZE = 20
        private const val PROVIDER_TIMEOUT_MS = 15_000L
        private const val HOME_TTL_MS = 10 * 60 * 1000L
        private const val DETAIL_TTL_MS = 24 * 60 * 60 * 1000L
        private const val KEY_LAST_HOME_REFRESH = "last_home_refresh"
        private const val KEY_PROVIDER = "preferred_provider"
    }
}
