package com.example.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.R
import com.example.data.localization.AppLanguage
import com.example.data.model.ServiceCatalog
import com.example.data.remote.CategoryDetectionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val Pine = Color(0xff153c30)
private val Paper = Color(0xfffaf9f5)
private val Peach = Color(0xffff9368)
private val Ink = Color(0xff192a24)
private val Quiet = Color(0xff58635e)
private val HeUi = FontFamily(
    Font(R.font.he_ui_500, FontWeight.Medium),
    Font(R.font.he_ui_600, FontWeight.SemiBold),
    Font(R.font.he_ui_700, FontWeight.Bold),
    Font(R.font.he_ui_800, FontWeight.ExtraBold)
)
private val HeDisplay = HeUi
private val HeUrdu = FontFamily(
    Font(R.font.he_urdu_500, FontWeight.Medium),
    Font(R.font.he_urdu_700, FontWeight.Bold)
)

@Composable
internal fun CustomerStart(
    language: AppLanguage,
    location: String,
    guest: Boolean,
    activeLabel: String?,
    activeDetail: String?,
    followUpLabel: String? = null,
    onFollowUp: (() -> Unit)? = null,
    onActive: () -> Unit,
    onArea: () -> Unit,
    onSignIn: () -> Unit,
    onService: (String) -> Unit,
    detect: suspend (String, String?) -> CategoryDetectionResult,
    onPlan: (String, CategoryDetectionResult) -> Unit,
    onOpenConcierge: ((String?) -> Unit)? = null,
    onOpenVoiceConcierge: (() -> Unit)? = null,
    conciergeHasHistory: Boolean = false
) {
    val ur = language == AppLanguage.URDU
    fun copy(en: String, urText: String) = if (ur) urText else en
    val ui = if (ur) HeUrdu else HeUi
    var draft by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var question by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val example = copy("Bedroom ka AC thanda nahi kar raha, kal aa sakte hain?",
        "بیڈروم کا اے سی ٹھنڈا نہیں کر رہا، کل آ سکتے ہیں؟")
    val prompt = copy("Tell me what’s wrong and when you’d like it fixed…", "مسئلہ اور مناسب وقت بتائیں")
    val send = copy("Plan my visit", "وزٹ کا منصوبہ بنائیں")
    fun submit() {
        if (busy) return
        if (guest) {
            onSignIn()
            return
        }
        val request = draft.trim()
        if (onOpenConcierge != null && question == null && request.length >= 3) {
            focus.clearFocus()
            draft = ""
            onOpenConcierge(request)
            return
        }
        val response = if (question == null) null else answer.trim()
        if (request.length < 3 || response?.isEmpty() == true) return
        focus.clearFocus()
        busy = true
        error = null
        scope.launch {
            try {
                val result = detect(request, response)
                val q = result.clarificationQuestion
                when {
                    !result.supported -> error = result.unsupportedReason
                        ?: copy("Try one of the services below.", "نیچے دی گئی سروسز میں سے انتخاب کریں۔")
                    response == null && result.needsClarification && !q.isNullOrBlank() -> question = q
                    else -> onPlan(if (response == null) request else "$request — $response", result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = copy("Couldn’t check that. Try again or choose a service.", "دوبارہ کوشش کریں یا سروس منتخب کریں۔")
            } finally {
                busy = false
            }
        }
    }
    val compact = LocalDensity.current.fontScale > 1.15f || LocalConfiguration.current.screenWidthDp < 350
    val height = (LocalConfiguration.current.screenHeightDp * .46f).coerceIn(296f,440f).dp
    CompositionLocalProvider(LocalLayoutDirection provides if (ur) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        ProvideTextStyle(TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, color = Ink, fontSize = 15.sp)) {
            Column(Modifier.fillMaxSize().background(Paper).imePadding().verticalScroll(rememberScrollState())
                .padding(bottom = 128.dp)) {
                Box(Modifier.fillMaxWidth().testTag("ai_first_home_hero")) {
                    if (activeLabel == null) {
                        Image(painterResource(R.drawable.he_room), null, Modifier.matchParentSize(),
                            alignment = Alignment.Center, contentScale = ContentScale.Crop)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            listOf(Color(0xcffdf7ec),Color(0x73fff9ed),Color.Transparent))))
                    }
                    Column(Modifier.fillMaxWidth().heightIn(min = if (activeLabel == null) height else 0.dp)
                        .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 66.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Home, null, tint = Pine)
                            Spacer(Modifier.width(6.dp))
                            Text("HomEase", fontFamily = HeUi, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                Row(Modifier.clip(CircleShape).background(Color(0xd9fffdf7))
                                    .clickable(onClick = onArea).heightIn(min = 48.dp)
                                    .testTag("home_area_pill").padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocationOn, null, Modifier.size(17.dp))
                                    Text(location.ifBlank { copy("Set area","علاقہ منتخب کریں") },
                                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        if (activeLabel == null) {
                            Text(copy("What needs\nfixing?", "کیا ٹھیک کروانا ہے؟"),
                                fontFamily = if (ur) HeUrdu else HeDisplay, color = Pine,
                                fontWeight = if (ur) FontWeight.Bold else FontWeight.ExtraBold,
                                fontSize = if (ur || compact) 34.sp else 44.sp,
                                letterSpacing = if (ur) 0.sp else (-1.2).sp, lineHeight = if (ur) 54.sp else 46.sp)
                            Text(copy("I’ll organise the visit.", "باقی ہم سنبھال لیں گے۔"), color = Pine)
                        } else {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                                .background(Pine).clickable(onClick = onActive).padding(22.dp)) {
                                Text(activeLabel, fontSize = 28.sp, lineHeight = 35.sp, color = Color.White,
                                    fontWeight = if (ur) FontWeight.Bold else FontWeight.ExtraBold,
                                    fontFamily = if (ur) ui else HeDisplay)
                                if (!activeDetail.isNullOrBlank()) Text(activeDetail, color = Color.White)
                                Spacer(Modifier.height(16.dp))
                                Text(copy("View visit", "تفصیل دیکھیں"), color = Color(0xffffbe98),
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().offset(y = (-50).dp).padding(horizontal = 18.dp)) {
                    Surface(shape = RoundedCornerShape(24.dp), color = Color(0xfcfffefa),
                        shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            val hint = question ?: prompt
                            if (question != null) {
                                Text(draft, color = Quiet)
                                Text(hint, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { question = null; answer = ""; error = null }, enabled = !busy) {
                                    Text(copy("Edit request","درخواست تبدیل کریں"))
                                }
                            }
                            val value = if (question == null) draft else answer
                            val canSend = !busy && (guest || value.trim().length >= (if (question == null) 3 else 1))
                            BasicTextField(value = value, enabled = !busy, onValueChange = {
                                if (question == null) draft = it.take(600) else answer = it.take(250)
                                error = null
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                .testTag("home_ai_prompt_input").semantics { contentDescription = hint },
                                textStyle = TextStyle(fontSize = 17.sp, lineHeight = 25.sp, fontFamily = ui,
                                    color = Ink, textDirection = TextDirection.Content),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submit() }),
                                decorationBox = { field ->
                                    Box {
                                        if (value.isEmpty()) Text(if (question == null) prompt else copy("Your answer","آپ کا جواب"),
                                            fontFamily = ui, fontSize = 17.sp, lineHeight = 25.sp, color = Quiet)
                                        field()
                                    }
                                })
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (guest) copy("Sign in to plan a visit", "وزٹ کے لیے سائن ان کریں")
                                    else copy("English or اردو","اردو یا انگریزی"), Modifier.weight(1f), color = Quiet,
                                    fontSize = 13.sp, fontFamily = ui)
                                IconButton(onClick = { submit() }, enabled = canSend, modifier = Modifier.size(48.dp)
                                    .background(if (canSend) Peach else Color(0xffffd6be), CircleShape)
                                    .testTag("home_understand_issue_btn")) {
                                    if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Pine, strokeWidth = 2.dp)
                                    else Icon(Icons.AutoMirrored.Filled.ArrowForward, send, tint = Pine)
                                }
                            }
                        }
                    }
                    error?.let { Text(it, Modifier.padding(top = 14.dp), color = Color(0xff983a1e)) }
                    if (activeLabel == null && draft.isEmpty()) {
                        if (!followUpLabel.isNullOrBlank() && onFollowUp != null) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy, onClick = onFollowUp)
                                    .padding(vertical = 18.dp)
                            ) {
                                Text(
                                    copy("Need another look?", "پچھلی سروس کا فالو اپ"),
                                    color = Color(0xffa34421),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(followUpLabel, fontSize = 14.sp, color = Ink)
                            }
                        } else {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) { draft = example; if (!guest) submit() }
                                    .padding(vertical = 18.dp)
                            ) {
                                Text(
                                    copy("Try an example", "مثال آزمائیں"),
                                    color = Color(0xffa34421),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(example, fontSize = 14.sp, color = Ink)
                            }
                        }
                    } else Spacer(Modifier.height(20.dp))
                    if (onOpenConcierge != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onOpenConcierge(null) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_concierge_chat_btn")
                            ) {
                                Text(
                                    text = if (conciergeHasHistory) {
                                        copy("Resume Concierge conversation →", "پچھلی کنسیئرج گفتگو جاری رکھیں ←")
                                    } else {
                                        copy("Open conversational HomEase Concierge →", "ہوم ایز کنسیئرج چیٹ کھولیں ←")
                                    },
                                    color = Pine,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                            if (onOpenVoiceConcierge != null) {
                                FilledTonalIconButton(
                                    onClick = onOpenVoiceConcierge,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("open_voice_concierge_btn"),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color(0xffeaf1ee),
                                        contentColor = Pine
                                    )
                                ) {
                                    Icon(Icons.Default.Mic, copy("Talk to HomEase", "آواز سے بات کریں"), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xffdfdfd7))
                    Text(copy("Services", "خدمات"), Modifier.padding(vertical = 14.dp),
                        fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    val shortcuts = listOf(
                        Triple("plumbing", R.drawable.he_plumbing_icon, copy("Plumbing","پلمبنگ")),
                        Triple("electrical", R.drawable.he_electrical_icon, copy("Electrical","بجلی")),
                        Triple("ac_repair", R.drawable.he_ac_icon, copy("AC repair","اے سی")),
                        Triple("appliance_repair", R.drawable.he_appliances_icon, copy("Appliances","گھریلو آلات"))
                    ).filter { shortcut -> ServiceCatalog.categories.any { it.id == shortcut.first } }
                    shortcuts.chunked(if (compact) 2 else 4).forEach { group ->
                        Row(Modifier.fillMaxWidth()) {
                            group.forEach { (key, icon, label) ->
                                Column(Modifier.weight(1f).testTag("cat_card_$key")
                                    .clickable(enabled = !busy) { onService(key) }.padding(bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(painterResource(icon), null, Modifier.size(56.dp)
                                        .background(Color(0xffefeee7), RoundedCornerShape(18.dp)).padding(10.dp))
                                    Text(label, Modifier.padding(top = 6.dp), fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
