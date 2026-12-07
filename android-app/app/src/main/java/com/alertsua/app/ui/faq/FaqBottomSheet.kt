package com.alertsua.app.ui.faq

import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.Build
import com.alertsua.app.BuildConfig
import com.alertsua.app.R
import com.alertsua.app.admob.AdManager
import kotlinx.coroutines.delay

private const val DONATE_URL = "https://send.monobank.ua/jar/L8aAoUYy2"

private const val DONATE_DESCRIPTION =
    "Додаток розробляється та підтримується незалежним розробником на власному ентузіазмі.\n" +
            "Якщо хочете подякувати та підтримати проєкт, можете задонатити будь-яку суму в «банку» Monobank — це сервіс українського банку monobank для збору коштів.\n" +
            "Зібрані кошти підуть на оплату серверів та розвиток додатку."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaqBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val faqItems = listOf(
        FAQItem(
            question = "Що це за додаток?",
            answer = "Додаток Тривога UA відображає інформацію про повітряні тривоги та інші загрози на мапі України.\nСервіс розроблений і підтримується незалежним розробником."
        ),
        FAQItem(
            question = "Чи є додаток офіційним джерелом інформації?",
            answer = "Ні, додаток не є офіційним джерелом інформації та не пов'язаний з державними органами. Це незалежний проєкт, який використовує дані з офіційних джерел."
        ),
        FAQItem(
            question = "Звідки отримуєте дані про тривоги?",
            answer = "Канал \"Повітряна тривога\", Офіційне API \"Повітряна тривога\" \nОфіційний канал, що повідомляє про повітряні тривоги та інші загрози."
        ),
        FAQItem(
            question = "Що означають жовтий та червоний рівні тривоги?",
            answer = "Існує два рівні загрози. Показники для оголошення рівнів небезпеки щотижня визначатимуть Генеральний штаб і Повітряні Сили ЗСУ разом з урядом, Міністерством оборони, МВС та ДСНС України.\n" +
                    "Жовтий рівень тривоги\n" +
                    "Базово оголошується під час нальоту безпілотників. Передбачає можливість продовження роботи бізнесу, транспорту та соціальних об'єктів за визначеними безпековими критеріями.\n" +
                    "Червоний рівень тривоги\n" +
                    "Ракетна небезпека, загроза застосування балістичних атак, а також масовані удари. Сигнал вимагає обов'язкового та негайного переходу в укриття."
        ),
        FAQItem(
            question = "Як отримувати сповіщення щодо повітряних тривог",
            answer = "Для отримання сповіщень щодо повітряних тривог, необхідно натиснути на потрібне місце на карті та натиснути кнопку \"Підписатися\""
        ),
        FAQItem(
            question = "Що означають кнопки у додатку?",
            answer = "![layers.png](layers.png) - Шари загроз: вибір Telegram-каналів, з яких на мапі показуються загрози, час останнього оновлення даних і кнопка «Оновити».\n" +
                    "![tg.png](tg.png) - Канал «Повітряні сили ЗСУ».\n" +
                    "![radar.png](radar.png) - Канал War Monitor.\n" +
                    "![rozvidka.png](rozvidka.png) - Канал «Розвідка Неба».\n" +
                    "Канали можна вмикати та вимикати в будь-якій комбінації.\n" +
                    "Якщо з'явиться інформація про переміщення БпЛА чи ракет у цих телеграм-каналах, на мапі автоматично з'явиться іконка загрози та приблизний напрямок руху.\n" +
                    "Натиснувши на іконку загрози, можна побачити повідомлення з телеграм-каналу-джерела щодо цієї загрози \n" +
                    "Зверніть увагу, що дані про рух об'єктів є орієнтовними та надходять із певною затримкою, без деталізації. \n" +
                    "Отримана інформація базується на автоматичному аналізі текстової інформації з телеграм-каналів із використанням штучного інтелекту.\n" +
                    "В процесі аналізу можуть виникати помилки та неточності пов'язані з неоднозначністю трактувань, застосування невідомих системі формулювань та інших нюансів пов'язаних з роботою ШІ.\n" +
                    "Через це ми не можемо гарантувати стовідсоткову достовірність і відповідність інформації реальній ситуації.\n" +
                    "Ми постійно працюємо над удосконаленням системи, з метою зменшення можливих неточностей і покращення якості наданої інформації.\n" +
                    "❗Не використовуйте цю інформацію для прийняття рішень, пов'язаних з особистою безпекою.\n" +
                    "![help.png](help.png) - Довідка (цей розділ)\n" +
                    "![heart.png](heart.png) - Подякувати розробнику\n" +
                    "![settings.png](settings.png) - Налаштування: мої підписки, звук і вібрація сповіщень, тема (системна / світла / темна), дозволи\n" +
                    "![fullscreen.png](fullscreen.png) - Повноекранний режим\n" +
                    "![legend.png](legend.png) - Позначення на мапі: що означають кольори, контури та значки"
        ),
        FAQItem(
            question = "Подякувати розробнику",
            answer = DONATE_DESCRIPTION
        ),
        FAQItem(
            question = "Написати нам",
            answer = "Натисніть цю кнопку, щоб відкрити поштовий клієнт із заповненим листом. У листі буде вказана технічна інформація про пристрій, версію Android та версію додатку."
        )
    )

    var expandedIndex by remember { mutableIntStateOf(-1) }

    // Пасхалка: подсчет нажатий на букву "П"
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    // Сброс счетчика если прошло 2 секунды с последнего нажатия
    LaunchedEffect(lastTapTime) {
        if (lastTapTime > 0) {
            delay(2000)
            if (System.currentTimeMillis() - lastTapTime >= 2000) {
                tapCount = 0
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Заголовок с пасхалкой на букве "П"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Клиабельная буква "П"
                    Text(
                        text = "П",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastTapTime < 2000) {
                                tapCount++
                            } else {
                                tapCount = 1
                            }
                            lastTapTime = currentTime

                            if (tapCount == 8) {
                                val newState = AdManager.toggleAds(context)
                                android.widget.Toast.makeText(
                                    context,
                                    if (newState) "🎉 Реклама отключена!" else "📺 Реклама включена",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                tapCount = 0
                            }
                        }
                    )

                    // Остальная часть заголовка
                    Text(
                        text = "итання - Відповіді",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Список вопросов и ответов
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    faqItems.forEachIndexed { index, item ->
                        FAQItemView(
                            item = item,
                            isExpanded = expandedIndex == index,
                            onToggle = {
                                expandedIndex = if (expandedIndex == index) -1 else index
                            },
                            onEmailClick = {
                                sendEmail(context)
                            }
                        )
                    }
                }

                // Кнопка закрытия
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("Закрити")
                }
            }
        }
    }
}

@Composable
private fun FAQItemView(
    item: FAQItem,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onEmailClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (isExpanded && item.question != "Написати нам")
                    MaterialTheme.colorScheme.primaryContainer
                else
                    Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (item.question == "Написати нам") {
                        onEmailClick()
                    } else {
                        onToggle()
                    }
                }
                .background(
                    if (item.question == "Написати нам")
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    else
                        Color.Transparent
                )
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.question,
                style = MaterialTheme.typography.bodyLarge,
                color = if (item.question == "Написати нам")
                    MaterialTheme.colorScheme.primary
                else if (isExpanded)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            if (item.question == "Написати нам") {
                Icon(
                    imageVector = Icons.Outlined.Email,
                    contentDescription = "Написати лист",
                    tint = MaterialTheme.colorScheme.primary
                )
            } else if (item.question == "Подякувати розробнику") {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = "Підтримати проєкт",
                    tint = Color(0xFFE91E63)
                )
            }
            // Прибираємо кнопку розгортання
        }

        if (isExpanded && item.question != "Написати нам") {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Заменяем маркеры иконок на реображение с иконками
                val parts = item.answer.split("\\n".toRegex())

                parts.forEach { line ->
                    if (line.isNotEmpty()) {
                        when {
                            faqIconLine(line) != null -> FaqIconRow(faqIconLine(line)!!)
                            line == "Жовтий рівень тривоги" -> {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF8f7838),
                                    lineHeight = 24.sp,
                                    modifier = Modifier.padding(start = 36.dp, top = 8.dp)
                                )
                            }
                            line == "Червоний рівень тривоги" -> {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFD7263D),
                                    lineHeight = 24.sp,
                                    modifier = Modifier.padding(start = 36.dp, top = 8.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.padding(start = 36.dp)
                                )
                            }
                        }
                    }
                }

                // Donation section: jar link button + QR code
                if (item.question == "Подякувати розробнику") {
                    Spacer(modifier = Modifier.height(16.dp))
                    DonateContent()
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// Opens the monobank jar link in a browser
private fun openDonateUrl(context: android.content.Context) {
    val intent = android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse(DONATE_URL)
    )

    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        android.widget.Toast.makeText(
            context,
            "Не вдалося відкрити посилання",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

// Відкриває поштовий клієнт напряму (без вибору середства відправки)
private fun sendEmail(context: android.content.Context) {
    val deviceInfo = """
        Технічна інформація:
        Пристрій: ${Build.MANUFACTURER} ${Build.MODEL}
        Версія Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        Версія додатку: ${BuildConfig.VERSION_NAME}
        Код версії: ${BuildConfig.VERSION_CODE}
    """.trimIndent()

    val body = """
        Опишіть проблему чи пропозицію:


        $deviceInfo
    """.trimIndent()

    val uri = android.net.Uri.parse(
        "mailto:alertuaapp@gmail.com" +
        "?subject=${android.net.Uri.encode("Питання щодо додатку Тривога UA")}" +
        "&body=${android.net.Uri.encode(body)}"
    )

    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, uri)

    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        android.widget.Toast.makeText(
            context,
            "Не вдалося відкрити поштову програму",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

data class FAQItem(
    val question: String,
    val answer: String
)

/** Диалог «Подякувати розробнику» — тот же контент, что в пункті FAQ (банка monobank + QR) */
@Composable
fun DonateDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Подякувати розробнику",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = DONATE_DESCRIPTION,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                DonateContent()
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("Закрити")
                }
            }
        }
    }
}

/** Кнопка банки monobank + QR-код — переиспользуется в пункті FAQ и в диалоге */
@Composable
private fun DonateContent() {
    val context = LocalContext.current

    Button(
        onClick = { openDonateUrl(context) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary
        )
    ) {
        Text("Відкрити банку monobank")
    }

    Spacer(modifier = Modifier.height(12.dp))

    Image(
        painter = painterResource(R.drawable.qr_mono_jar),
        contentDescription = "QR-код для поповнення банки monobank",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { openDonateUrl(context) }
    )
}

/** Строка ответа FAQ вида «![x.png](x.png) - текст» → значок + текст. */
private class FaqIconLine(
    val vector: ImageVector? = null,
    val drawableRes: Int? = null,
    val tint: Color?,
    val text: String,
)

@Composable
private fun faqIconLine(line: String): FaqIconLine? {
    val marker = Regex("""!\[([a-z]+)\.png]\([a-z]+\.png\)""").find(line) ?: return null
    // Значок сам служит маркером списка — «•» перед текстом не нужен.
    val text = line.substring(marker.range.last + 1).trimStart(' ', '-', '—', '•').trim()
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    return when (marker.groupValues[1]) {
        "tg" -> FaqIconLine(drawableRes = R.drawable.tg, tint = null, text = text)
        "radar" -> FaqIconLine(drawableRes = R.drawable.ic_threat_layers_war_monitor, tint = null, text = text)
        "rozvidka" -> FaqIconLine(drawableRes = R.drawable.ic_threat_layers_rozvidkaneba, tint = null, text = text)
        "layers" -> FaqIconLine(vector = Icons.Outlined.Layers, tint = onSurface, text = text)
        "help" -> FaqIconLine(vector = Icons.AutoMirrored.Outlined.HelpOutline, tint = onSurface, text = text)
        "heart" -> FaqIconLine(vector = Icons.Outlined.FavoriteBorder, tint = Color(0xFFE91E63), text = text)
        "settings" -> FaqIconLine(vector = Icons.Outlined.Settings, tint = onSurface, text = text)
        "fullscreen" -> FaqIconLine(vector = Icons.Outlined.Fullscreen, tint = onSurface, text = text)
        "legend" -> FaqIconLine(vector = Icons.Outlined.Info, tint = primary, text = text)
        else -> null
    }
}

@Composable
private fun FaqIconRow(item: FaqIconLine) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        // Значок по первой строке текста (lineHeight 26sp ≈ 24dp + 1dp сверху).
        val iconModifier = Modifier.padding(top = 1.dp).size(24.dp)
        val tint = item.tint ?: Color.Unspecified
        when {
            item.vector != null -> Icon(item.vector, contentDescription = null, modifier = iconModifier, tint = tint)
            item.drawableRes != null -> Icon(
                painter = painterResource(item.drawableRes),
                contentDescription = null,
                modifier = iconModifier,
                tint = tint,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = item.text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 26.sp,
        )
    }
}
