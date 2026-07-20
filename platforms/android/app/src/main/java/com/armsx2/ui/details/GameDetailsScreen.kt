package com.armsx2.ui.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.armsx2.EnglishTitles
import com.armsx2.GameInfo
import com.armsx2.PlayTime
import com.armsx2.data.library.GameLibraryRepository
import com.armsx2.i18n.str
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ArmsBackdrop
import com.armsx2.ui.common.ArmsTopBar
import com.armsx2.ui.common.GameCoverArt
import com.armsx2.ui.common.RoundAction
import com.armsx2.ui.common.StatusChip
import com.armsx2.ui.common.initialPadFocus
import com.armsx2.ui.common.padFocusRing

/**
 * Game details hub (GameHub-style): hero cover art with a gradient scrim, title
 * and region/compatibility badges, a prominent Play button, play-time stats, and
 * shortcuts (per-game settings). Reached by tapping a cover in the library —
 * the tap used to launch the game directly; launching now happens from here.
 */
@Composable
fun GameDetailsScreen(
    game: GameInfo,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val title = game.displayTitle(EnglishTitles.enabled.value)

    // Same launch path the library uses (HomeViewModel.launch): mark the game
    // played for the Recently Played shelf, then hand the resolved path to the VM.
    fun play() {
        GameLibraryRepository(context).markPlayed(game)
        val launchPath = if (game.uri.scheme == "file") game.uri.path ?: game.uri.toString() else game.uri.toString()
        MainActivityRuntime.launchGame(launchPath, game)
    }

    ArmsBackdrop {
        Column(Modifier.fillMaxSize()) {
            ArmsTopBar(
                title = title,
                leading = {
                    RoundAction(
                        "‹",
                        str("action.back"),
                        onBack,
                        framed = true,
                        buttonSize = 44.dp,
                        buttonShape = RoundedCornerShape(14.dp),
                        subtleFrame = true,
                    )
                },
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                // Hero: large cover with a scrim so the overlaid title and badges
                // stay readable over any box art.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                ) {
                    GameCoverArt(game, Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                    ),
                                ),
                            ),
                    )
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp),
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            game.region?.let { region ->
                                StatusChip("${game.regionFlag.orEmpty()} $region".trim())
                            }
                            StatusChip(game.extension.ifBlank { game.platform.key.uppercase() })
                            if (game.compatibility > 0) {
                                Text(
                                    "★".repeat(game.compatibility),
                                    color = Color(0xFFFFC857),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                // Gamepad: Play grabs the initial focus (d-pad starts here) and both
                // it and the settings row get the shared visible focus ring.
                Button(
                    onClick = ::play,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .initialPadFocus(game.uri.toString())
                        .padFocusRing(RoundedCornerShape(18.dp)),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("▶  ${str("action.play")}", style = MaterialTheme.typography.titleMedium)
                }

                Spacer(Modifier.height(18.dp))
                val playedText = PlayTime.formatPlayed(PlayTime.playedSeconds(game.serial))
                val lastPlayedText = PlayTime.formatLastPlayed(PlayTime.lastPlayedMillis(game.serial))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailsStatCard(
                        label = str("games.details.playTime"),
                        value = playedText.ifBlank { str("games.details.neverPlayed") },
                        modifier = Modifier.weight(1f),
                    )
                    DetailsStatCard(
                        label = str("games.details.lastPlayed"),
                        value = lastPlayedText.ifBlank { "—" },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(18.dp))
                DetailsActionRow("⚙", str("action.settings")) {
                    UiNavigator.navigate(AppRoute.Settings(game = game))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun DetailsStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailsActionRow(glyph: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .padFocusRing(RoundedCornerShape(18.dp))
            .fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(glyph, color = MaterialTheme.colorScheme.primary, fontSize = 20.sp)
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
