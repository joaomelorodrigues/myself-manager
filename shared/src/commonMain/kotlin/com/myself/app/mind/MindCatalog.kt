package com.myself.app.mind

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

enum class Evidence { STRONG, MODERATE, LIMITED }

data class Citation(val text: String, val url: String)

data class MindExercise(
    val id: String,
    val title: String,
    val minutes: String,
    val trains: String,
    val evidence: Evidence,
    val honest: String,
    val citations: List<Citation>,
    val metric: String,
    val lowerBetter: Boolean,
    val group: String = "essencial",
    val essential: Boolean = true,
)

const val MIND_DISCLAIMER =
    "Os exercícios da secção Mente baseiam-se em tarefas usadas em estudos científicos. A investigação mostra que, com prática, melhoras de forma fiável nas tarefas que treinas e, por vezes, em tarefas parecidas. Não há evidência sólida de que aumentem o QI, a inteligência geral ou previnam doenças como a demência em adultos saudáveis. Para a saúde do cérebro, o que tem mais suporte é o exercício físico, o sono, a gestão do stress e manter-te ativo social e mentalmente. Usa a Mente como um hábito diário de foco, não como tratamento. Isto não é aconselhamento médico."

const val MIND_FOOTER =
    "Melhora a tarefa que treinas; benefícios gerais não estão comprovados. Não é aconselhamento médico."

private val simons = Citation(
    "Simons et al. (2016). Do \"Brain-Training\" Programs Work? Psychological Science in the Public Interest.",
    "https://doi.org/10.1177/1529100616661983",
)
private val basak = Citation(
    "Basak et al. (2020). Differential effects of cognitive training modules. Psychology and Aging.",
    "https://doi.org/10.1037/pag0000442",
)
private val melby2016 = Citation(
    "Melby-Lervåg, Redick e Hulme (2016). Working memory training does not improve intelligence or far transfer. Perspectives on Psychological Science.",
    "https://doi.org/10.1177/1745691616635612",
)
private val enge = Citation(
    "Enge et al. (2014). No evidence for true training and transfer effects after inhibitory control training. J Exp Psychol Learn Mem Cogn.",
    "https://doi.org/10.1037/a0036165",
)

val MIND_EXERCISES: List<MindExercise> = listOf(
    MindExercise(
        "visual-field", "Campo visual", "2 min",
        "Velocidade de processamento e atenção periférica.",
        Evidence.MODERATE,
        "Melhora a velocidade e a atenção que treinas. Em pessoas com mais de 65 anos, o ensaio ACTIVE associou este tipo de treino a menos dificuldade nas tarefas diárias; o resultado sobre demência é marginal e não se aplica como promessa. Não transfere para outros testes neuropsicológicos.",
        listOf(
            Citation("Edwards et al. (2017). Speed of processing training results in lower risk of dementia. Alzheimer's & Dementia: TRCI.", "https://doi.org/10.1016/j.trci.2017.09.002"),
            Citation("Edwards et al. (2018). Systematic review of useful field of view training. Neurosci Biobehav Rev.", "https://doi.org/10.1016/j.neubiorev.2017.11.004"),
            Citation("Rebok et al. (2014). Ten-year effects of the ACTIVE cognitive training trial. J Am Geriatr Soc.", "https://doi.org/10.1111/jgs.12607"),
        ),
        "Limiar (ms)", true, group = "attention",
    ),
    MindExercise(
        "nback", "N-back", "2 min",
        "Memória de trabalho: atualizar o que acabaste de ver.",
        Evidence.STRONG,
        "A evidência é forte para melhorares no próprio n-back. Para inteligência fluida e para a vida real, a evidência é limitada. A app não trata isto como treino de QI.",
        listOf(
            Citation("Soveri et al. (2017). Working memory training revisited. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-016-1217-0"),
            Citation("Au et al. (2015). Improving fluid intelligence with working memory training. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-014-0699-x"),
            melby2016,
        ),
        "N máximo", false, group = "memory",
    ),
    MindExercise(
        "corsi", "Span de memória", "2 min",
        "Memória de curto prazo, visual e verbal.",
        Evidence.MODERATE,
        "Há melhorias fiáveis, mas de curto prazo, em tarefas parecidas de memória de trabalho. Não melhora a leitura, a aritmética nem o raciocínio.",
        listOf(
            Citation("Melby-Lervåg e Hulme (2013). Is working memory training effective? Developmental Psychology.", "https://doi.org/10.1037/a0028228"),
            melby2016,
        ),
        "Span", false, group = "memory",
    ),
    MindExercise(
        "stroop", "Stroop", "2 min",
        "Atenção seletiva: a cor da tinta, não a palavra.",
        Evidence.LIMITED,
        "Praticar o Stroop melhora o próprio Stroop. Há pouca evidência de que melhore o autocontrolo em geral.",
        listOf(enge, simons),
        "Efeito (ms)", true, group = "attention",
    ),
    MindExercise(
        "gono", "Go / No-Go", "2 min",
        "Inibição: tocar ou ficar parado.",
        Evidence.LIMITED,
        "O treino pode ter um efeito pequeno e sobretudo de curto prazo. Não está demonstrado que a inibição geral melhore face a um controlo ativo.",
        listOf(
            Citation("Allom, Mullan e Hagger (2016). Does inhibitory control training improve health behaviour? Health Psychol Rev.", "https://doi.org/10.1080/17437199.2015.1051078"),
            enge,
        ),
        "Erros (vermelho + verde)", true, group = "attention",
    ),
    MindExercise(
        "task-switch", "Troca de tarefas", "2 min",
        "Flexibilidade: mudar de regra depressa.",
        Evidence.MODERATE,
        "Há transferência próxima para tarefas de troca parecidas. Um estudo pequeno também viu transferência mais larga; não chega para o prometer.",
        listOf(
            Citation("Karbach e Kray (2009). How useful is executive control training? Developmental Science.", "https://doi.org/10.1111/j.1467-7687.2009.00846.x"),
            basak,
        ),
        "Custo de troca (ms)", true, group = "reasoning",
    ),
    MindExercise(
        "rotation", "Rotação mental", "2 min",
        "Raciocínio espacial.",
        Evidence.STRONG,
        "O treino espacial tem um efeito médio e duradouro e transfere para outras tarefas espaciais. É transferência dentro do espaço, não um ganho geral.",
        listOf(Citation("Uttal et al. (2013). The malleability of spatial skills. Psychological Bulletin.", "https://doi.org/10.1037/a0028446")),
        "Acerto (%)", false, group = "reasoning",
    ),
    MindExercise(
        "loci", "Palácio da memória", "3 min",
        "Memorizar uma lista com sítios que já conheces.",
        Evidence.MODERATE,
        "A técnica melhora a memorização com o método dos loci. Não torna a memória «em geral» melhor.",
        listOf(
            Citation("Twomey e Kroneisen (2021). The loci method as a mnemonic device. Q J Exp Psychol.", "https://doi.org/10.1177/1747021821993457"),
            Citation("Dresler et al. (2017). Mnemonic training reshapes brain networks. Neuron.", "https://doi.org/10.1016/j.neuron.2017.02.003"),
        ),
        "Itens certos", false, group = "memory",
    ),
    MindExercise(
        "recall", "Lembra-te", "1 min",
        "Reter o que escolheres: números, nomes, factos.",
        Evidence.STRONG,
        "Testar a memória produz melhor retenção do que reler. O efeito é dos mais sólidos, mas só para o material que praticas.",
        listOf(Citation("Adesope, Trevisan e Sundararajan (2017). Rethinking the use of tests. Review of Educational Research.", "https://doi.org/10.3102/0034654316689306")),
        "Certas (%)", false, group = "memory",
    ),
    MindExercise(
        "breathe", "Respiração focada", "3–10 min",
        "Atenção sustentada e notar quando a mente foge.",
        Evidence.MODERATE,
        "O efeito médio é pequeno. Supera quem não faz nada, mas não supera controlos ativos. Vale como hábito de foco.",
        listOf(
            Citation("Whitfield et al. (2022). Mindfulness-based programs and cognitive function. Neuropsychology Review.", "https://doi.org/10.1007/s11065-021-09519-y"),
            Citation("Basso et al. (2019). Brief daily meditation enhances attention, memory and mood. Behavioural Brain Research.", "https://doi.org/10.1016/j.bbr.2018.08.023"),
        ),
        "Minutos", false, group = "attention",
    ),
    MindExercise(
        "schulte", "Tabela de Schulte", "2 min",
        "Pesquisa visual e atenção.",
        Evidence.LIMITED,
        "Não há RCT verificado desta tabela. Espera-se melhoria só na própria tarefa. Serve de aquecimento.",
        listOf(simons),
        "Tempo (s)", true, group = "attention",
    ),
    MindExercise(
        "hands", "Paz e polegar", "2 min",
        "Coordenação das duas mãos, ao ritmo.",
        Evidence.MODERATE,
        "O exercício físico que exige coordenação tem suporte moderado para a função executiva. Este gesto em si não foi estudado isoladamente: a evidência do drill é limitada.",
        listOf(
            Citation("Ludyga et al. (2023). Exercise and cognitive training on executive function. Eur J Sport Sci.", "https://doi.org/10.1080/17461391.2022.2099765"),
            Citation("Northey et al. (2018). Exercise interventions for cognitive function in adults older than 50. Br J Sports Med.", "https://doi.org/10.1136/bjsports-2016-096587"),
        ),
        "Ritmo (bpm)", false, group = "coordenacao",
    ),
    MindExercise(
        "arithmetic", "Cálculo mental", "1 min",
        "Fluência numérica.",
        Evidence.LIMITED,
        "Um ensaio em idosos viu ganhos, sem controlo ativo e sem dados sólidos em adultos jovens. O ganho seguro é ficares mais rápido nas contas que praticas.",
        listOf(Citation("Uchida e Kawashima (2008). Reading and solving arithmetic problems. AGE.", "https://doi.org/10.1007/s11357-007-9044-x")),
        "Certas / min", false,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "mot", "Rastreio", "2 min",
        "Atenção dividida: seguir vários objetos em movimento.",
        Evidence.LIMITED,
        "Treina seguir vários objetos ao mesmo tempo; não há prova de que melhore o desempenho no desporto ou na condução.",
        listOf(
            Citation("Vater, Gray e Holcombe (2021). A critical systematic review of the Neurotracker perceptual-cognitive training tool. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-021-01892-2"),
            Citation("Harris et al. (2020). Testing the effects of 3D multiple object tracking training on near, mid and far transfer. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2020.00196"),
        ),
        "Alvos", false,
        group = "attention",
        essential = false,
    ),
    MindExercise(
        "change-detection", "Deteção de mudança", "2 min",
        "Memória visual de curto prazo.",
        Evidence.LIMITED,
        "Melhora a deteção de mudanças visuais e tarefas muito parecidas.",
        listOf(Citation("Norris, Hall e Gathercole (2019). Can short-term memory be trained? Memory & Cognition.", "https://doi.org/10.3758/s13421-019-00901-z")),
        "Capacidade K", false,
        group = "attention",
        essential = false,
    ),
    MindExercise(
        "span", "Contas e letras", "3 min",
        "Memória de trabalho sob interferência.",
        Evidence.MODERATE,
        "Melhora tarefas de memória de trabalho do mesmo tipo; não aumenta o raciocínio ou o QI.",
        listOf(
            Citation("Harrison et al. (2013). Working memory training may increase working memory capacity but not fluid intelligence. Psychological Science.", "https://doi.org/10.1177/0956797613492984"),
            melby2016,
        ),
        "Letras certas", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "reasoning", "Raciocínio relacional", "3 min",
        "Integrar relações: matrizes e quem é maior do que quem.",
        Evidence.LIMITED,
        "Ficas melhor a resolver este tipo de problemas; o ganho geral no raciocínio é incerto em adultos.",
        listOf(
            Citation("Mackey et al. (2011). Differential effects of reasoning and speed training in children. Developmental Science.", "https://doi.org/10.1111/j.1467-7687.2010.01005.x"),
            Citation("Mackey, Whitaker e Bunge (2012). Experience-dependent plasticity in white matter microstructure. Frontiers in Neuroanatomy.", "https://doi.org/10.3389/fnana.2012.00032"),
            Citation("Baniqued et al. (2015). Working memory, reasoning, and task switching training. PLoS ONE.", "https://doi.org/10.1371/journal.pone.0142169"),
        ),
        "Regras", false,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "multi", "Duas tarefas", "3 min",
        "Controlo cognitivo quando há duas coisas ao mesmo tempo.",
        Evidence.MODERATE,
        "Melhora a capacidade de fazer duas coisas ao mesmo tempo neste tipo de tarefa; os efeitos noutras capacidades não se mantiveram.",
        listOf(
            Citation("Anguera et al. (2013). Video game training enhances cognitive control in older adults. Nature.", "https://doi.org/10.1038/nature12486"),
            Citation("Anguera et al. (2021). Long-term maintenance of multitasking abilities following video game training in older adults. Neurobiology of Aging.", "https://doi.org/10.1016/j.neurobiolaging.2021.02.023"),
        ),
        "Custo (%)", true,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "faces", "Rosto e nome", "3 min",
        "Ligar um rosto a um nome com uma imagem.",
        Evidence.MODERATE,
        "Ajuda a decorar nomes quando usas a técnica; não melhora a memória para tudo.",
        listOf(
            Citation("Chen et al. (2022). Long-term effects of mnemonic training in healthy older adults. Psychology and Aging.", "https://doi.org/10.1037/pag0000712"),
            Citation("Sandberg et al. (2021). Ancient mnemonic in new format. J Gerontol B Psychol Sci Soc Sci.", "https://doi.org/10.1093/geronb/gbaa216"),
        ),
        "Pares certos (%)", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "prospective", "Lembrar de fazer", "2 min",
        "Cumprir uma intenção mais tarde.",
        Evidence.MODERATE,
        "A técnica «se-então» ajuda a lembrar intenções; os lembretes continuam a ser a ajuda mais eficaz.",
        listOf(
            Citation("Tse et al. (2023). Prospective memory training in older adults. Neuropsychology Review.", "https://doi.org/10.1007/s11065-022-09536-5"),
            Citation("Jones, Benge e Scullin (2021). Preserving prospective memory in daily life. Neuropsychology.", "https://doi.org/10.1037/neu0000704"),
        ),
        "Intenções (%)", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "open-monitoring", "Monitorização aberta", "3–5 min",
        "Notar o que surge sem te prenderes a isso. É bem-estar, não treino cognitivo.",
        Evidence.LIMITED,
        "Variante de meditação que pode favorecer a geração de ideias; evidência preliminar.",
        listOf(
            Citation("Colzato, Ozturk e Hommel (2012). Meditate to create. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2012.00116"),
            Citation("Lippelt, Hommel e Colzato (2014). Focused attention, open monitoring and loving kindness meditation. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2014.01083"),
        ),
        "Minutos", false,
        group = "wellbeing",
        essential = false,
    ),
    MindExercise(
        "gratitude", "Diário de gratidão", "1–2 min",
        "Humor e ansiedade. Não é treino cognitivo.",
        Evidence.MODERATE,
        "Pode melhorar o humor e reduzir a ansiedade; não é um treino cognitivo.",
        listOf(Citation("Diniz et al. (2023). The effects of gratitude interventions. Einstein (São Paulo).", "https://doi.org/10.31744/einstein_journal/2023RW0371")),
        "Dias", false,
        group = "wellbeing",
        essential = false,
    ),
    MindExercise(
        "expressive-writing", "Escrita expressiva", "3 min",
        "Descarregar o que preocupa. Não é treino cognitivo.",
        Evidence.MODERATE,
        "Escrever sobre o que te preocupa tem um efeito positivo pequeno na saúde psicológica.",
        listOf(Citation("Frattaroli (2006). Experimental disclosure and its moderators. Psychological Bulletin.", "https://doi.org/10.1037/0033-2909.132.6.823")),
        "Sessões", false,
        group = "wellbeing",
        essential = false,
    ),
)

fun mindExercise(id: String): MindExercise = MIND_EXERCISES.first { it.id == id }

fun evidenceLabel(evidence: Evidence) = when (evidence) {
    Evidence.STRONG -> "Evidência forte"
    Evidence.MODERATE -> "Evidência moderada"
    Evidence.LIMITED -> "Evidência limitada"
}

fun weekB(date: LocalDate): Boolean = isoWeekOfYear(date) % 2 == 1

/** ISO-8601 week number (weeks start on Monday; week 1 holds the year's first Thursday). */
internal fun isoWeekOfYear(date: LocalDate): Int {
    val thursday = date.plus(DayOfWeek.THURSDAY.isoDayNumber - date.dayOfWeek.isoDayNumber, DateTimeUnit.DAY)
    return (thursday.dayOfYear - 1) / 7 + 1
}

/** About 10 minutes. Even ISO weeks are the original core; odd weeks use exercises 13–17. */
fun sessionPlan(date: LocalDate): List<String> {
    val memory = mutableListOf("recall")
    when (date.dayOfWeek) {
        DayOfWeek.MONDAY, DayOfWeek.THURSDAY -> memory += "loci"
        DayOfWeek.TUESDAY, DayOfWeek.SATURDAY -> memory += "faces"
        DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY -> memory += "prospective"
        else -> Unit
    }
    val extra = weekB(date)
    val core = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> listOf(if (extra) "span" else "nback")
        DayOfWeek.TUESDAY -> if (extra) listOf("multi") else listOf("task-switch", "stroop")
        DayOfWeek.WEDNESDAY -> if (extra) listOf("change-detection") else listOf("rotation", "schulte")
        DayOfWeek.THURSDAY -> listOf(if (extra) "reasoning" else "nback")
        DayOfWeek.FRIDAY -> if (extra) listOf("mot") else listOf("task-switch", "gono")
        DayOfWeek.SATURDAY -> listOf(if (extra) "reasoning" else "rotation")
        else -> listOf(if (extra) "span" else "corsi")
    }
    return listOf("breathe", "visual-field") + core + memory
}

fun breathMinutes(date: LocalDate): Int {
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    return if (weekend) 10 else 3
}

data class MindPlace(
    val page: String,
    val queue: List<String> = emptyList(),
    val step: Int = 0,
    val exerciseId: String? = null,
    val engaged: Boolean = false,
    val confirmLeave: Boolean = false,
)

sealed interface MindBack {
    data class Update(val place: MindPlace) : MindBack
    data object Close : MindBack
}

/** System back. A run (or a game) in progress asks before leaving and never records a score. */
fun mindBack(place: MindPlace): MindBack = when {
    place.confirmLeave -> MindBack.Update(place.copy(confirmLeave = false))
    place.page == "hub" -> MindBack.Close
    place.page == "info" -> MindBack.Update(place.copy(page = "hub", exerciseId = null))
    (place.page == "play" || place.page == "game") && place.engaged -> MindBack.Update(place.copy(confirmLeave = true))
    place.page == "play" || place.page == "game" -> MindBack.Update(leaveExercise(place))
    else -> MindBack.Close
}

/** X or back always lands on the Mind list. Exercises already finished in a session keep their score. */
fun leaveExercise(place: MindPlace): MindPlace =
    place.copy(page = "hub", exerciseId = null, queue = emptyList(), step = 0, engaged = false, confirmLeave = false)

fun stair(level: Int, streak: Int, correct: Boolean, min: Int, max: Int): Pair<Int, Int> {
    if (!correct) return level.minus(1).coerceAtLeast(min) to 0
    val next = streak + 1
    return if (next >= 2) level.plus(1).coerceAtMost(max) to 0 else level to next
}
