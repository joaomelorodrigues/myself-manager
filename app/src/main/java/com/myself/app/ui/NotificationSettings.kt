package com.myself.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.Surface as CardSurface
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import androidx.compose.material3.MaterialTheme

@Composable
fun NotificationSettings() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun arm(enable: Boolean, save: (Boolean) -> Unit) {
        save(enable)
        ReminderScheduler.reschedule(context)
        if (enable && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var training by rememberSaveable { mutableStateOf(ReminderPrefs.trainingEnabled(context)) }
    var trainHour by rememberSaveable { mutableStateOf(ReminderPrefs.trainingHour(context)) }
    var trainMinute by rememberSaveable { mutableStateOf(ReminderPrefs.trainingMinute(context)) }
    var morning by rememberSaveable { mutableStateOf(ReminderPrefs.morningEnabled(context)) }
    var morningHour by rememberSaveable { mutableStateOf(ReminderPrefs.morningHour(context)) }
    var morningMinute by rememberSaveable { mutableStateOf(ReminderPrefs.morningMinute(context)) }
    var rest by rememberSaveable { mutableStateOf(ReminderPrefs.restEnabled(context)) }
    var nas by rememberSaveable { mutableStateOf(ReminderPrefs.nasEnabled(context)) }
    var meal by rememberSaveable { mutableStateOf(ReminderPrefs.mealEnabled(context)) }
    var lead by rememberSaveable { mutableStateOf(ReminderPrefs.mealLead(context)) }
    var leadOpen by rememberSaveable { mutableStateOf(false) }
    var supper by rememberSaveable { mutableStateOf(ReminderPrefs.supperEnabled(context)) }
    var batch by rememberSaveable { mutableStateOf(ReminderPrefs.batchEnabled(context)) }
    var fastOpen by rememberSaveable { mutableStateOf(ReminderPrefs.fastOpenEnabled(context)) }
    var fastClose by rememberSaveable { mutableStateOf(ReminderPrefs.fastCloseEnabled(context)) }
    var summary by rememberSaveable { mutableStateOf(ReminderPrefs.fastSummaryEnabled(context)) }
    var bed by rememberSaveable { mutableStateOf(ReminderPrefs.bedtimeEnabled(context)) }
    var mente by rememberSaveable { mutableStateOf(ReminderPrefs.menteEnabled(context)) }
    var menteHour by rememberSaveable { mutableStateOf(ReminderPrefs.menteHour(context)) }
    var menteMinute by rememberSaveable { mutableStateOf(ReminderPrefs.menteMinute(context)) }
    var bemestar by rememberSaveable { mutableStateOf(ReminderPrefs.bemEstarEnabled(context)) }
    var bemestarHour by rememberSaveable { mutableStateOf(ReminderPrefs.bemEstarHour(context)) }
    var bemestarMinute by rememberSaveable { mutableStateOf(ReminderPrefs.bemEstarMinute(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Notificações", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        NoticeGroup("Treino") {
            NoticeRow(
                "Lembrete de dia de treino",
                "${clock(trainHour, trainMinute)} · só nos dias com sessão",
                training,
                { training = it; arm(it, { on -> ReminderPrefs.setTraining(context, on) }) },
                if (training) {
                    {
                        TimePickerDialog(context, { _, h, m ->
                            trainHour = h
                            trainMinute = m
                            ReminderPrefs.setTrainingTime(context, h, m)
                            ReminderScheduler.reschedule(context)
                        }, trainHour, trainMinute, true).show()
                    }
                } else {
                    null
                },
            )
            NoticeRow(
                "Próximo treino",
                "${clock(morningHour, morningMinute)} · nome do plano e da sessão",
                morning,
                { morning = it; arm(it, { on -> ReminderPrefs.setMorning(context, on) }) },
                if (morning) {
                    {
                        TimePickerDialog(context, { _, h, m ->
                            morningHour = h
                            morningMinute = m
                            ReminderPrefs.setMorningTime(context, h, m)
                            ReminderScheduler.reschedule(context)
                        }, morningHour, morningMinute, true).show()
                    }
                } else {
                    null
                },
            )
            NoticeRow("Fim do descanso", "Quando o temporizador chega a zero", rest, {
                rest = it
                arm(it) { on -> ReminderPrefs.setRest(context, on) }
                if (!it) ReminderScheduler.cancelRest(context)
            })
            NoticeRow("Treino guardado no NAS", "Avisa se o envio correu bem ou falhou", nas, {
                nas = it
                arm(it) { on -> ReminderPrefs.setNas(context, on) }
            })
        }
        NoticeGroup("Nutrição") {
            NoticeRow(
                "Próxima refeição",
                "$lead min antes · salta as que já comeste",
                meal,
                { meal = it; arm(it, { on -> ReminderPrefs.setMeal(context, on) }) },
                if (meal) { { leadOpen = true } } else null,
            )
            NoticeRow("Ceia / quark", "Às 22:30, se ainda couber na janela", supper, {
                supper = it
                arm(it) { on -> ReminderPrefs.setSupper(context, on) }
            })
            NoticeRow("Preparação de domingo", "Domingo às 10:00", batch, {
                batch = it
                arm(it) { on -> ReminderPrefs.setBatch(context, on) }
            })
        }
        NoticeGroup("Jejum") {
            NoticeRow("Janela a abrir", "5 min antes de começar", fastOpen, {
                fastOpen = it
                arm(it) { on -> ReminderPrefs.setFastOpen(context, on) }
            })
            NoticeRow("Janela a fechar", "30 min antes de fechar", fastClose, {
                fastClose = it
                arm(it) { on -> ReminderPrefs.setFastClose(context, on) }
            })
            NoticeRow("Resumo de amanhã", "Às 21:30, se o dia seguinte tiver jejum", summary, {
                summary = it
                arm(it) { on -> ReminderPrefs.setFastSummary(context, on) }
            })
        }
        NoticeGroup("Mente") {
            NoticeRow(
                "Sessão Mente",
                "${clock(menteHour, menteMinute)} · foco do dia",
                mente,
                { mente = it; arm(it) { on -> ReminderPrefs.setMente(context, on) } },
                if (mente) {
                    {
                        TimePickerDialog(context, { _, h, m ->
                            menteHour = h
                            menteMinute = m
                            ReminderPrefs.setMenteTime(context, h, m)
                            ReminderScheduler.reschedule(context)
                        }, menteHour, menteMinute, true).show()
                    }
                } else {
                    null
                },
            )
            NoticeRow(
                "Bem-estar à noite",
                "${clock(bemestarHour, bemestarMinute)} · gratidão, não é treino",
                bemestar,
                { bemestar = it; arm(it) { on -> ReminderPrefs.setBemEstar(context, on) } },
                if (bemestar) {
                    {
                        TimePickerDialog(context, { _, h, m ->
                            bemestarHour = h
                            bemestarMinute = m
                            ReminderPrefs.setBemEstarTime(context, h, m)
                            ReminderScheduler.reschedule(context)
                        }, bemestarHour, bemestarMinute, true).show()
                    }
                } else {
                    null
                },
            )
        }
        NoticeGroup("Sono / geral") {
            NoticeRow("Hora de deitar", "Às 23:00", bed, {
                bed = it
                arm(it) { on -> ReminderPrefs.setBedtime(context, on) }
            })
        }
    }
    if (leadOpen) {
        DismissDialog(onDismiss = { leadOpen = false }, title = "Antecedência") {
            Column {
                listOf(5, 10, 15, 30).forEach { minutes ->
                    TextButton(onClick = {
                        lead = minutes
                        ReminderPrefs.setMealLead(context, minutes)
                        ReminderScheduler.reschedule(context)
                        leadOpen = false
                    }) { Text("$minutes min", color = TextPrimary) }
                }
            }
        }
    }
}

@Composable
private fun NoticeGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Primary, style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(24.dp), color = CardSurface) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = { content() })
        }
    }
}

@Composable
private fun NoticeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    onAdjust: (() -> Unit)? = null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).then(if (onAdjust != null) Modifier.clickable(onClick = onAdjust) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = if (onAdjust != null) Primary else TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked, onChecked)
        }
        HorizontalDivider(color = Hairline)
    }
}

private fun clock(hour: Int, minute: Int) = "%02d:%02d".format(hour, minute)
