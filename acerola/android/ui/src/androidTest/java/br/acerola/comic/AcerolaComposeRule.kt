package br.acerola.comic

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import br.acerola.comic.common.ux.theme.AcerolaTheme

/** Shows [content] inside [AcerolaTheme]: the components read their colors from it and fail without it. */
fun ComposeContentTestRule.setAcerolaContent(content: @Composable () -> Unit) = setContent { AcerolaTheme(content = content) }
