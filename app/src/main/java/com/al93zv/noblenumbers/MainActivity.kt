package com.al93zv.noblenumbers

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.my.target.ads.Reward
import com.my.target.ads.RewardedAd
import com.my.target.common.models.IAdLoadingError
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                NobleNumbersApp()
            }
        }
    }
}

private enum class Screen { Menu, Game, Settings, Records }
private enum class MoveDirection { Left, Right, Up, Down }

private data class Cell(val row: Int, val column: Int)

private data class Tile(
    val id: Long,
    val value: Int,
    val row: Int,
    val column: Int,
    val isFrozen: Boolean = false,
    val frozenMovesRemaining: Int = 0
)

private data class Board(val size: Int = DEFAULT_SIZE, val tiles: List<Tile> = emptyList()) {
    init {
        require(size in SUPPORTED_SIZES) { "Unsupported Noble Numbers board size: $size." }
        require(tiles.all { it.row in 0 until size && it.column in 0 until size })
    }

    fun tileAt(row: Int, column: Int): Tile? = tiles.firstOrNull { it.row == row && it.column == column }

    fun emptyCells(): List<Cell> {
        val occupied = tiles.map { Cell(it.row, it.column) }.toSet()
        return buildList {
            for (row in 0 until size) {
                for (column in 0 until size) {
                    val cell = Cell(row, column)
                    if (cell !in occupied) add(cell)
                }
            }
        }
    }

    fun maxTileValue(): Int = tiles.maxOfOrNull { it.value } ?: 0

    companion object {
        const val DEFAULT_SIZE = 5
        val SUPPORTED_SIZES = listOf(4, 5, 8)
    }
}

private data class GameState(
    val board: Board = Board(),
    val score: Int = 0,
    val bestScore: Int = 0,
    val targetReached: Boolean = false,
    val frozenModeEnabled: Boolean = false,
    val gameOver: Boolean = false,
    val shuffleUses: Int = 0,
    val nextTileId: Long = 1L
) {
    val maxTile: Int = board.maxTileValue()
    val shuffleAvailable: Boolean = gameOver && shuffleUses < MAX_SHUFFLES_PER_GAME

    companion object {
        const val MAX_SHUFFLES_PER_GAME = 3
    }
}

private data class MoveResult(
    val board: Board,
    val scoreDelta: Int,
    val moved: Boolean,
    val nextTileId: Long,
    val createdTarget: Boolean,
    val merged: Boolean
)

private data class SpawnResult(val board: Board, val nextTileId: Long, val spawnedTile: Tile?)

private class GameOverChecker {
    fun isGameOver(board: Board): Boolean {
        if (board.emptyCells().isNotEmpty()) return false
        for (row in 0 until board.size) {
            for (column in 0 until board.size) {
                val tile = board.tileAt(row, column) ?: continue
                val right = board.tileAt(row, column + 1)
                val down = board.tileAt(row + 1, column)
                if (right?.value == tile.value || down?.value == tile.value) return false
            }
        }
        return true
    }
}

private class TileSpawner(private val random: Random = Random.Default) {
    fun startingTileCount(): Int = random.nextInt(3) + 2
    fun nextTileValue(): Int = if (random.nextFloat() < 0.8f) 2 else 4

    fun spawnTile(board: Board, nextTileId: Long, frozenModeEnabled: Boolean): SpawnResult {
        val emptyCells = board.emptyCells()
        if (emptyCells.isEmpty()) return SpawnResult(board, nextTileId, null)

        val cell = emptyCells[random.nextInt(emptyCells.size)]
        val isFrozen = frozenModeEnabled && random.nextFloat() < FROZEN_TILE_CHANCE
        val tile = Tile(
            id = nextTileId,
            value = nextTileValue(),
            row = cell.row,
            column = cell.column,
            isFrozen = isFrozen,
            frozenMovesRemaining = if (isFrozen) FROZEN_MOVE_COUNT else 0
        )
        return SpawnResult(board.copy(tiles = board.tiles + tile), nextTileId + 1, tile)
    }

    companion object {
        const val FROZEN_MOVE_COUNT = 3
        const val FROZEN_TILE_CHANCE = 0.2f
    }
}

private class MoveResolver {
    fun move(board: Board, direction: MoveDirection, nextTileId: Long): MoveResult {
        val lines = when (direction) {
            MoveDirection.Left -> (0 until board.size).map { row ->
                resolveLine((0 until board.size).map { column -> board.tileAt(row, column) }) { index -> row to index }
            }
            MoveDirection.Right -> (0 until board.size).map { row ->
                resolveLine((board.size - 1 downTo 0).map { column -> board.tileAt(row, column) }) { index -> row to board.size - 1 - index }
            }
            MoveDirection.Up -> (0 until board.size).map { column ->
                resolveLine((0 until board.size).map { row -> board.tileAt(row, column) }) { index -> index to column }
            }
            MoveDirection.Down -> (0 until board.size).map { column ->
                resolveLine((board.size - 1 downTo 0).map { row -> board.tileAt(row, column) }) { index -> board.size - 1 - index to column }
            }
        }

        val newTiles = lines.flatMap { it.tiles }.sortedWith(compareBy<Tile> { it.row }.thenBy { it.column })
        val moved = comparableTiles(newTiles) != comparableTiles(board.tiles)
        val scoreDelta = lines.sumOf { it.scoreDelta }
        val createdTarget = newTiles.any { it.value >= GameEngine.TARGET_TILE } &&
            board.tiles.none { it.value >= GameEngine.TARGET_TILE }

        return MoveResult(
            board = board.copy(tiles = newTiles),
            scoreDelta = scoreDelta,
            moved = moved,
            nextTileId = nextTileId,
            createdTarget = createdTarget,
            merged = scoreDelta > 0
        )
    }

    private fun resolveLine(source: List<Tile?>, toRowColumn: (Int) -> Pair<Int, Int>): LineResult {
        val slots = MutableList<TileSlot?>(source.size) { null }
        var nextFreeIndex = 0
        var scoreDelta = 0

        source.forEachIndexed { sourceIndex, tile ->
            if (tile == null) return@forEachIndexed
            if (tile.isFrozen) {
                val (row, column) = toRowColumn(sourceIndex)
                slots[sourceIndex] = TileSlot(tile.copy(row = row, column = column), canMerge = true)
                nextFreeIndex = max(nextFreeIndex, sourceIndex + 1)
                return@forEachIndexed
            }

            val lastSlotIndex = slots.indexOfLast { it != null }
            val lastSlot = slots.getOrNull(lastSlotIndex)
            if (lastSlot != null && lastSlot.canMerge && lastSlot.tile.value == tile.value) {
                val existing = lastSlot.tile
                val mergedValue = existing.value * 2
                slots[lastSlotIndex] = TileSlot(existing.copy(value = mergedValue, isFrozen = false, frozenMovesRemaining = 0), canMerge = false)
                scoreDelta += mergedValue
            } else {
                while (nextFreeIndex < slots.size && slots[nextFreeIndex] != null) nextFreeIndex++
                if (nextFreeIndex < slots.size) {
                    val (row, column) = toRowColumn(nextFreeIndex)
                    slots[nextFreeIndex] = TileSlot(tile.copy(row = row, column = column), canMerge = true)
                    nextFreeIndex++
                }
            }
        }

        return LineResult(slots.mapNotNull { it?.tile }, scoreDelta)
    }

    private fun comparableTiles(tiles: List<Tile>): Set<ComparableTile> =
        tiles.map { ComparableTile(it.value, it.row, it.column, it.isFrozen, it.frozenMovesRemaining) }.toSet()
}

private data class TileSlot(val tile: Tile, val canMerge: Boolean)
private data class LineResult(val tiles: List<Tile>, val scoreDelta: Int)
private data class ComparableTile(
    val value: Int,
    val row: Int,
    val column: Int,
    val isFrozen: Boolean,
    val frozenMovesRemaining: Int
)

private class GameEngine(
    private val random: Random = Random.Default,
    private val moveResolver: MoveResolver = MoveResolver(),
    private val gameOverChecker: GameOverChecker = GameOverChecker()
) {
    private val tileSpawner = TileSpawner(random)

    fun newGame(bestScore: Int = 0, boardSize: Int = Board.DEFAULT_SIZE): GameState {
        var board = Board(boardSize)
        var nextTileId = 1L
        repeat(tileSpawner.startingTileCount()) {
            val spawn = tileSpawner.spawnTile(board, nextTileId, frozenModeEnabled = false)
            board = spawn.board
            nextTileId = spawn.nextTileId
        }
        return GameState(board = board, bestScore = bestScore, nextTileId = nextTileId)
    }

    fun move(state: GameState, direction: MoveDirection): GameState {
        if (state.gameOver) return state
        val result = moveResolver.move(state.board, direction, state.nextTileId)
        if (!result.moved) return state

        val score = state.score + result.scoreDelta
        val targetReached = state.targetReached || result.createdTarget
        val spawn = tileSpawner.spawnTile(decrementFrozenTiles(result.board), result.nextTileId, targetReached)
        val gameOver = gameOverChecker.isGameOver(spawn.board)

        return state.copy(
            board = spawn.board,
            score = score,
            bestScore = max(state.bestScore, score),
            targetReached = targetReached,
            frozenModeEnabled = targetReached,
            gameOver = gameOver,
            nextTileId = spawn.nextTileId
        )
    }

    fun shuffleTiles(state: GameState): GameState {
        if (!state.shuffleAvailable) return state
        val shuffledBoard = shuffledPlayableBoard(state.board)
        return state.copy(
            board = shuffledBoard,
            gameOver = gameOverChecker.isGameOver(shuffledBoard),
            shuffleUses = state.shuffleUses + 1
        )
    }

    private fun decrementFrozenTiles(board: Board): Board {
        val tiles = board.tiles.map { tile ->
            if (!tile.isFrozen) {
                tile
            } else {
                val remaining = tile.frozenMovesRemaining - 1
                if (remaining <= 0) tile.copy(isFrozen = false, frozenMovesRemaining = 0)
                else tile.copy(frozenMovesRemaining = remaining)
            }
        }
        return board.copy(tiles = tiles)
    }

    private fun shuffledPlayableBoard(board: Board): Board {
        var shuffled = board
        repeat(SHUFFLE_ATTEMPTS) {
            shuffled = randomlyShuffleBoard(board)
            if (!gameOverChecker.isGameOver(shuffled)) return shuffled
        }
        return forceAdjacentPairIfPossible(shuffled)
    }

    private fun randomlyShuffleBoard(board: Board): Board {
        val cells = cells(board).shuffled(random).take(board.tiles.size)
        return board.copy(
            tiles = board.tiles.shuffled(random).zip(cells).map { (tile, cell) ->
                tile.copy(row = cell.row, column = cell.column)
            }
        )
    }

    private fun forceAdjacentPairIfPossible(board: Board): Board {
        val pairTiles = board.tiles.groupBy { it.value }.values.firstOrNull { it.size >= 2 }?.shuffled(random)?.take(2)
            ?: return board
        val cellPair = adjacentCellPairs(board).shuffled(random).firstOrNull() ?: return board
        val selectedIds = pairTiles.map { it.id }.toSet()
        val remainingCells = cells(board).filter { it != cellPair.first && it != cellPair.second }.shuffled(random)
        val remainingTiles = board.tiles.filter { it.id !in selectedIds }.shuffled(random)
        return board.copy(
            tiles = listOf(
                pairTiles[0].copy(row = cellPair.first.row, column = cellPair.first.column),
                pairTiles[1].copy(row = cellPair.second.row, column = cellPair.second.column)
            ) + remainingTiles.zip(remainingCells).map { (tile, cell) -> tile.copy(row = cell.row, column = cell.column) }
        )
    }

    private fun cells(board: Board): List<Cell> = buildList {
        for (row in 0 until board.size) for (column in 0 until board.size) add(Cell(row, column))
    }

    private fun adjacentCellPairs(board: Board): List<Pair<Cell, Cell>> = buildList {
        for (row in 0 until board.size) {
            for (column in 0 until board.size) {
                val cell = Cell(row, column)
                if (column + 1 < board.size) add(cell to Cell(row, column + 1))
                if (row + 1 < board.size) add(cell to Cell(row + 1, column))
            }
        }
    }

    companion object {
        const val TARGET_TILE = 64
        private const val SHUFFLE_ATTEMPTS = 24
    }
}

private data class AppSettings(val soundEnabled: Boolean = true, val vibrationEnabled: Boolean = true, val language: String = "ru")

private class Preferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("noble_numbers", Context.MODE_PRIVATE)

    fun settings(): AppSettings = AppSettings(
        soundEnabled = prefs.getBoolean("sound_enabled", true),
        vibrationEnabled = prefs.getBoolean("vibration_enabled", true),
        language = prefs.getString("language", "ru") ?: "ru"
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean("sound_enabled", settings.soundEnabled)
            .putBoolean("vibration_enabled", settings.vibrationEnabled)
            .putString("language", settings.language)
            .apply()
    }

    fun bestScore(boardSize: Int): Int = prefs.getInt("best_score_$boardSize", 0)

    fun saveBestScore(boardSize: Int, score: Int) {
        if (score > bestScore(boardSize)) prefs.edit().putInt("best_score_$boardSize", score).apply()
    }

    fun boardSize(): Int = prefs.getInt("board_size", Board.DEFAULT_SIZE).takeIf { it in Board.SUPPORTED_SIZES } ?: Board.DEFAULT_SIZE

    fun saveBoardSize(size: Int) {
        prefs.edit().putInt("board_size", size).apply()
    }

    fun saveGame(state: GameState) {
        prefs.edit().putString("saved_game", encodeState(state)).apply()
    }

    fun savedGame(): GameState? = prefs.getString("saved_game", null)?.let(::decodeState)

    fun clearSavedGame() {
        prefs.edit().remove("saved_game").apply()
    }

    private fun encodeState(state: GameState): String {
        val tiles = state.board.tiles.joinToString(";") {
            listOf(it.id, it.value, it.row, it.column, if (it.isFrozen) 1 else 0, it.frozenMovesRemaining).joinToString(",")
        }
        return listOf(
            state.board.size,
            state.score,
            state.bestScore,
            if (state.targetReached) 1 else 0,
            if (state.frozenModeEnabled) 1 else 0,
            if (state.gameOver) 1 else 0,
            state.shuffleUses,
            state.nextTileId,
            tiles
        ).joinToString("|")
    }

    private fun decodeState(value: String): GameState? = runCatching {
        val parts = value.split("|", limit = 9)
        val tiles = parts.getOrNull(8).orEmpty().split(";").filter { it.isNotBlank() }.map {
            val fields = it.split(",")
            Tile(
                id = fields[0].toLong(),
                value = fields[1].toInt(),
                row = fields[2].toInt(),
                column = fields[3].toInt(),
                isFrozen = fields[4] == "1",
                frozenMovesRemaining = fields[5].toInt()
            )
        }
        GameState(
            board = Board(parts[0].toInt(), tiles),
            score = parts[1].toInt(),
            bestScore = parts[2].toInt(),
            targetReached = parts[3] == "1",
            frozenModeEnabled = parts[4] == "1",
            gameOver = parts[5] == "1",
            shuffleUses = parts[6].toInt(),
            nextTileId = parts[7].toLong()
        )
    }.getOrNull()
}

private class SoundPlayer(context: Context) {
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val swipeSound = soundPool.load(context, R.raw.sfx_tile_swipe, 1)
    private val clickSound = soundPool.load(context, R.raw.sfx_button_click, 1)

    fun swipe(enabled: Boolean) {
        if (enabled) soundPool.play(swipeSound, 0.55f, 0.55f, 1, 0, 1f)
    }

    fun click(enabled: Boolean) {
        if (enabled) soundPool.play(clickSound, 0.65f, 0.65f, 1, 0, 1f)
    }

    fun release() = soundPool.release()
}

private class VkRewardedAdsManager(
    context: Context,
    private val slotId: Int = BuildConfig.VK_ADS_REWARDED_SLOT_ID
) {
    private val appContext = context.applicationContext
    private var rewardedAd: RewardedAd? = null
    private var loading = false

    val configured: Boolean = slotId > 0
    var isRewardedAdAvailable by mutableStateOf(false)
        private set

    fun loadRewardedAd() {
        if (!configured || loading || rewardedAd != null) return

        loading = true
        isRewardedAdAvailable = false
        val ad = RewardedAd(slotId, appContext)
        rewardedAd = ad
        ad.listener = object : RewardedAd.RewardedAdListener {
            override fun onLoad(rewardedAd: RewardedAd) {
                loading = false
                isRewardedAdAvailable = true
            }

            override fun onNoAd(error: IAdLoadingError, rewardedAd: RewardedAd) {
                clearAd(rewardedAd)
            }

            override fun onClick(rewardedAd: RewardedAd) = Unit
            override fun onDisplay(rewardedAd: RewardedAd) = Unit
            override fun onDismiss(rewardedAd: RewardedAd) = Unit
            override fun onFailedToShow(rewardedAd: RewardedAd) = Unit
            override fun onReward(reward: Reward, rewardedAd: RewardedAd) = Unit
        }
        ad.load()
    }

    fun showRewardedAd(activity: Activity, onRewardEarned: () -> Unit, onUnavailable: () -> Unit) {
        if (!configured) {
            onRewardEarned()
            return
        }

        val ad = rewardedAd
        if (ad == null) {
            onUnavailable()
            loadRewardedAd()
            return
        }

        rewardedAd = null
        isRewardedAdAvailable = false
        var rewardReceived = false
        var dismissed = false
        var delivered = false

        fun deliverAfterDismissal() {
            if (rewardReceived && dismissed && !delivered) {
                delivered = true
                onRewardEarned()
            }
        }

        ad.listener = object : RewardedAd.RewardedAdListener {
            override fun onReward(reward: Reward, rewardedAd: RewardedAd) {
                rewardReceived = true
                deliverAfterDismissal()
            }

            override fun onDismiss(rewardedAd: RewardedAd) {
                dismissed = true
                deliverAfterDismissal()
                rewardedAd.destroy()
                loadRewardedAd()
            }

            override fun onFailedToShow(rewardedAd: RewardedAd) {
                onUnavailable()
                rewardedAd.destroy()
                loadRewardedAd()
            }

            override fun onNoAd(error: IAdLoadingError, rewardedAd: RewardedAd) {
                onUnavailable()
                clearAd(rewardedAd)
                loadRewardedAd()
            }

            override fun onClick(rewardedAd: RewardedAd) = Unit
            override fun onDisplay(rewardedAd: RewardedAd) = Unit
            override fun onLoad(rewardedAd: RewardedAd) = Unit
        }
        ad.show(activity)
    }

    private fun clearAd(ad: RewardedAd) {
        if (rewardedAd == ad) rewardedAd = null
        loading = false
        isRewardedAdAvailable = false
        ad.destroy()
    }
}

private class NobleNumbersViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = Preferences(application)
    private val engine = GameEngine()
    private val adsManager = VkRewardedAdsManager(application)
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            application.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            application.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    var screen by mutableStateOf(Screen.Menu)
        private set
    var settings by mutableStateOf(preferences.settings())
        private set
    var boardSize by mutableStateOf(preferences.boardSize())
        private set
    var state by mutableStateOf(preferences.savedGame() ?: engine.newGame(preferences.bestScore(boardSize), boardSize))
        private set
    var showNewGameDialog by mutableStateOf(false)
        private set

    val adsConfigured: Boolean
        get() = adsManager.configured

    init {
        adsManager.loadRewardedAd()
    }

    fun navigate(screen: Screen) {
        this.screen = screen
    }

    fun startNewGame() {
        state = engine.newGame(preferences.bestScore(boardSize), boardSize)
        preferences.saveGame(state)
        showNewGameDialog = false
        screen = Screen.Game
    }

    fun requestNewGame() {
        showNewGameDialog = true
    }

    fun dismissNewGameDialog() {
        showNewGameDialog = false
    }

    fun continueGame() {
        screen = Screen.Game
    }

    fun move(direction: MoveDirection) {
        val before = state
        val moved = engine.move(before, direction)
        if (moved != before) {
            state = moved
            preferences.saveBestScore(moved.board.size, moved.bestScore)
            preferences.saveGame(moved)
            vibrate(24)
        }
    }

    fun shuffle() {
        state = engine.shuffleTiles(state)
        preferences.saveGame(state)
        vibrate(40)
    }

    fun shuffleWithAd(activity: Activity?) {
        if (!state.shuffleAvailable) return
        if (activity == null) {
            shuffle()
            return
        }

        adsManager.showRewardedAd(
            activity = activity,
            onRewardEarned = { shuffle() },
            onUnavailable = {}
        )
    }

    fun setSoundEnabled(enabled: Boolean) {
        settings = settings.copy(soundEnabled = enabled)
        preferences.saveSettings(settings)
    }

    fun setVibrationEnabled(enabled: Boolean) {
        settings = settings.copy(vibrationEnabled = enabled)
        preferences.saveSettings(settings)
    }

    fun setLanguage(language: String) {
        settings = settings.copy(language = language)
        preferences.saveSettings(settings)
    }

    fun chooseBoardSize(size: Int) {
        if (size !in Board.SUPPORTED_SIZES) return
        boardSize = size
        preferences.saveBoardSize(size)
        state = engine.newGame(preferences.bestScore(size), size)
        preferences.saveGame(state)
    }

    fun bestScore(size: Int): Int = preferences.bestScore(size)

    private fun vibrate(durationMs: Long) {
        if (!settings.vibrationEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(durationMs)
        }
    }
}

private fun nobleNumbersViewModelFactory(application: Application): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(NobleNumbersViewModel::class.java)) {
                return NobleNumbersViewModel(application) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

@Composable
private fun NobleNumbersApp() {
    val context = LocalContext.current
    val viewModel: NobleNumbersViewModel = viewModel(
        factory = nobleNumbersViewModelFactory(context.applicationContext as Application)
    )
    val activity = context.findActivity()
    val strings = stringsFor(viewModel.settings.language)
    val soundPlayer = rememberSoundPlayer(context)

    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.noble_table_bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x33120A04), Color(0xAA120A04))))
        )

        when (viewModel.screen) {
            Screen.Menu -> MainMenu(
                strings = strings,
                canContinue = viewModel.state.board.tiles.isNotEmpty(),
                onPlay = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.continueGame() },
                onNewGame = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.requestNewGame() },
                onRecords = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Records) },
                onSettings = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Settings) }
            )
            Screen.Game -> GameScreen(
                state = viewModel.state,
                strings = strings,
                onMove = { direction ->
                    viewModel.move(direction)
                    soundPlayer.swipe(viewModel.settings.soundEnabled)
                },
                onNewGame = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.requestNewGame() },
                onSettings = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Settings) },
                onMenu = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Menu) },
                onShuffle = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.shuffleWithAd(activity) }
            )
            Screen.Settings -> SettingsScreen(
                strings = strings,
                settings = viewModel.settings,
                boardSize = viewModel.boardSize,
                onSound = viewModel::setSoundEnabled,
                onVibration = viewModel::setVibrationEnabled,
                onLanguage = viewModel::setLanguage,
                onBoardSize = viewModel::chooseBoardSize,
                onBack = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Menu) }
            )
            Screen.Records -> RecordsScreen(
                strings = strings,
                bestScores = Board.SUPPORTED_SIZES.associateWith(viewModel::bestScore),
                onBack = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.navigate(Screen.Menu) }
            )
        }

        if (viewModel.showNewGameDialog) {
            AlertDialog(
                onDismissRequest = viewModel::dismissNewGameDialog,
                title = { Text(strings.newGame) },
                text = { Text(strings.newGameMessage) },
                confirmButton = {
                    TextButton(onClick = { soundPlayer.click(viewModel.settings.soundEnabled); viewModel.startNewGame() }) {
                        Text(strings.start)
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissNewGameDialog) { Text(strings.cancel) }
                }
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun rememberSoundPlayer(context: Context): SoundPlayer {
    val player = androidx.compose.runtime.remember(context) { SoundPlayer(context.applicationContext) }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}

@Composable
private fun MainMenu(
    strings: UiStrings,
    canContinue: Boolean,
    onPlay: () -> Unit,
    onNewGame: () -> Unit,
    onRecords: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.menu_title_logo),
            contentDescription = strings.appName,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 22.dp),
            contentScale = ContentScale.Fit
        )
        if (canContinue) NobleButton(strings.continueText, onPlay)
        NobleButton(strings.newGame, onNewGame)
        NobleButton(strings.records, onRecords)
        NobleButton(strings.settings, onSettings)
    }
}

@Composable
private fun GameScreen(
    state: GameState,
    strings: UiStrings,
    onMove: (MoveDirection) -> Unit,
    onNewGame: () -> Unit,
    onSettings: () -> Unit,
    onMenu: () -> Unit,
    onShuffle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            HudPanel(strings.score, state.score.toString(), Modifier.weight(1f))
            Spacer(Modifier.size(10.dp))
            HudPanel(strings.best, state.bestScore.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${strings.target}: ${state.maxTile}/${GameEngine.TARGET_TILE}",
                color = Color(0xFFF8E8C4),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (state.frozenModeEnabled) strings.frozenMode else "",
                color = Color(0xFF9FECFF),
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
        BoardView(state.board, onMove)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NobleSmallButton(strings.newGame, Modifier.weight(1f), onNewGame)
            NobleSmallButton(strings.settings, Modifier.weight(1f), onSettings)
            NobleSmallButton(strings.menu, Modifier.weight(1f), onMenu)
        }
    }

    if (state.gameOver) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x99000000)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFEAD7AF))
                    .border(2.dp, Color(0xFF6C3E1C), RoundedCornerShape(8.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(strings.gameOver, fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color(0xFF3D2412))
                Text("${strings.finalScore}: ${state.score}", color = Color(0xFF3D2412), fontSize = 18.sp)
                Spacer(Modifier.height(14.dp))
                if (state.shuffleAvailable) {
                    NobleSmallButton("${strings.shuffle} (${GameState.MAX_SHUFFLES_PER_GAME - state.shuffleUses})", Modifier.fillMaxWidth(), onShuffle)
                    Spacer(Modifier.height(8.dp))
                }
                NobleSmallButton(strings.newGame, Modifier.fillMaxWidth(), onNewGame)
            }
        }
    }
}

@Composable
private fun BoardView(board: Board, onMove: (MoveDirection) -> Unit) {
    var dragX = 0f
    var dragY = 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2C1C0F))
            .border(3.dp, Color(0xFF7A4A24), RoundedCornerShape(8.dp))
            .padding(if (board.size == 8) 5.dp else 8.dp)
            .pointerInput(board) {
                detectDragGestures(
                    onDragStart = { dragX = 0f; dragY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    },
                    onDragEnd = {
                        val direction = if (abs(dragX) > abs(dragY)) {
                            if (dragX > 0) MoveDirection.Right else MoveDirection.Left
                        } else {
                            if (dragY > 0) MoveDirection.Down else MoveDirection.Up
                        }
                        if (abs(dragX) > 24 || abs(dragY) > 24) onMove(direction)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (board.size == 8) 4.dp else 7.dp)) {
            for (row in 0 until board.size) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(if (board.size == 8) 4.dp else 7.dp)) {
                    for (column in 0 until board.size) {
                        TileView(
                            tile = board.tileAt(row, column),
                            boardSize = board.size,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TileView(tile: Tile?, boardSize: Int, modifier: Modifier = Modifier) {
    val fontSize = when (boardSize) {
        8 -> if ((tile?.value ?: 0) >= 1024) 12.sp else 14.sp
        5 -> if ((tile?.value ?: 0) >= 1024) 18.sp else 22.sp
        else -> if ((tile?.value ?: 0) >= 1024) 24.sp else 30.sp
    }
    val shape = RoundedCornerShape(if (boardSize == 8) 5.dp else 8.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(tileColor(tile?.value ?: 0))
            .border(if (tile?.isFrozen == true) 2.dp else 1.dp, if (tile?.isFrozen == true) Color(0xFF9FEAFF) else Color(0x553B2614), shape),
        contentAlignment = Alignment.Center
    ) {
        if (tile != null) {
            Text(
                text = tile.value.toString(),
                color = if (tile.value <= 4) Color(0xFF3D2412) else Color(0xFFFFF3D6),
                fontSize = fontSize,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = if (tile.isFrozen) 0.92f else 1f }
            )
            if (tile.isFrozen) {
                Text(
                    text = tile.frozenMovesRemaining.toString(),
                    color = Color(0xFF064D66),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                )
            }
        }
    }
}

private fun tileColor(value: Int): Color = when (value) {
    0 -> Color(0x55E4C996)
    2 -> Color(0xFFEADCB9)
    4 -> Color(0xFFE6C98C)
    8 -> Color(0xFFD49A51)
    16 -> Color(0xFFBC6F3C)
    32 -> Color(0xFF9E4B36)
    64 -> Color(0xFF7F3C59)
    128 -> Color(0xFF4E6F68)
    256 -> Color(0xFF3C6C8F)
    512 -> Color(0xFF654F9A)
    1024 -> Color(0xFF8A4E7B)
    else -> Color(0xFF2E5C4A)
}

@Composable
private fun SettingsScreen(
    strings: UiStrings,
    settings: AppSettings,
    boardSize: Int,
    onSound: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onLanguage: (String) -> Unit,
    onBoardSize: (Int) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(strings.settings) }
        item { SwitchRow(strings.sound, settings.soundEnabled, onSound) }
        item { SwitchRow(strings.vibration, settings.vibrationEnabled, onVibration) }
        item {
            SettingPanel(strings.language) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NobleSmallButton("Русский", Modifier.weight(1f)) { onLanguage("ru") }
                    NobleSmallButton("English", Modifier.weight(1f)) { onLanguage("en") }
                }
            }
        }
        item {
            SettingPanel(strings.boardSize) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Board.SUPPORTED_SIZES.forEach { size ->
                        NobleSmallButton(
                            label = if (size == boardSize) "$size x $size *" else "$size x $size",
                            modifier = Modifier.weight(1f)
                        ) { onBoardSize(size) }
                    }
                }
            }
        }
        item { NobleButton(strings.back, onBack) }
    }
}

@Composable
private fun RecordsScreen(strings: UiStrings, bestScores: Map<Int, Int>, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ScreenTitle(strings.records)
        bestScores.forEach { (size, score) ->
            SettingPanel("$size x $size") {
                Text("${strings.best}: $score", color = Color(0xFF3D2412), fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        NobleButton(strings.back, onBack)
    }
}

@Composable
private fun ScreenTitle(title: String) {
    Text(
        text = title,
        color = Color(0xFFFFF0C7),
        fontSize = 32.sp,
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingPanel(label) {
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingPanel(label: String, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFEAD7AF))
            .border(2.dp, Color(0xFF6C3E1C), RoundedCornerShape(8.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFF3D2412), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Box(Modifier.weight(1.2f), contentAlignment = Alignment.CenterEnd) { content() }
    }
}

@Composable
private fun HudPanel(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xDDEAD7AF))
            .border(2.dp, Color(0xFF6C3E1C), RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = Color(0xFF5B3518), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color(0xFF2B180B), fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun NobleButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(56.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B3E1D), contentColor = Color(0xFFFFF2D0))
    ) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NobleSmallButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF6B3E1D))
            .border(1.dp, Color(0xFFFFE1A3), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFFFF2D0), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
}

private data class UiStrings(
    val appName: String,
    val continueText: String,
    val newGame: String,
    val records: String,
    val settings: String,
    val score: String,
    val best: String,
    val target: String,
    val frozenMode: String,
    val menu: String,
    val gameOver: String,
    val finalScore: String,
    val shuffle: String,
    val sound: String,
    val vibration: String,
    val language: String,
    val boardSize: String,
    val back: String,
    val newGameMessage: String,
    val start: String,
    val cancel: String
)

private fun stringsFor(language: String): UiStrings = if (language == "en") {
    UiStrings(
        appName = "Noble Numbers",
        continueText = "Continue",
        newGame = "New Game",
        records = "Records",
        settings = "Settings",
        score = "Score",
        best = "Best",
        target = "Target",
        frozenMode = "Frozen Mode",
        menu = "Menu",
        gameOver = "Game Over",
        finalScore = "Final Score",
        shuffle = "Shuffle",
        sound = "Sound",
        vibration = "Vibration",
        language = "Language",
        boardSize = "Board size",
        back = "Back",
        newGameMessage = "Start a new game? Current progress will be lost.",
        start = "Start",
        cancel = "Cancel"
    )
} else {
    UiStrings(
        appName = "Noble Numbers",
        continueText = "Продолжить",
        newGame = "Новая игра",
        records = "Рекорды",
        settings = "Настройки",
        score = "Счет",
        best = "Лучший",
        target = "Цель",
        frozenMode = "Заморозка",
        menu = "Меню",
        gameOver = "Игра окончена",
        finalScore = "Итоговые очки",
        shuffle = "Перемешать",
        sound = "Звук",
        vibration = "Вибрация",
        language = "Язык",
        boardSize = "Размер поля",
        back = "Назад",
        newGameMessage = "Начать новую игру? Текущий прогресс будет потерян.",
        start = "Начать",
        cancel = "Отмена"
    )
}
