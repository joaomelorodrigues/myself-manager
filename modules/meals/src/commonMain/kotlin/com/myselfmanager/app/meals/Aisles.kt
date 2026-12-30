package com.myselfmanager.app.meals

import com.myselfmanager.app.platform.stripAccents

/** The aisles groceries and the pantry are grouped by, in the order a shop is walked. */
enum class Aisle(val key: String, val label: String) {
    PRODUCE("produce", "Fruit and veg"),
    BAKERY("bakery", "Bread and bakery"),
    MEAT("meat", "Meat and fish"),
    DAIRY("dairy", "Dairy and eggs"),
    PANTRY("pantry", "Cupboard"),
    SPICES("spices", "Herbs, spices and sauces"),
    FROZEN("frozen", "Frozen"),
    DRINKS("drinks", "Drinks"),
    HOUSEHOLD("household", "Household"),
    OTHER("other", "Other");

    companion object {
        fun of(key: String?): Aisle = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/**
 * Words that put a name in an aisle, English and Portuguese, without accents. The first aisle with
 * a word of the name wins, so the more telling ones come first ("tomato paste" is the cupboard's,
 * "frozen peas" the freezer's).
 */
private val AISLE_WORDS: List<Pair<Aisle, Set<String>>> = listOf(
    Aisle.FROZEN to setOf("frozen", "congelado", "congelada", "congelados", "congeladas", "ice cream", "gelado"),
    Aisle.SPICES to setOf(
        "salt", "pepper", "peppercorn", "paprika", "cumin", "cinnamon", "nutmeg", "turmeric", "curry", "chilli flakes",
        "oregano", "thyme dried", "dried", "bay leaf", "bay leaves", "vanilla", "stock cube", "bouillon", "soy sauce", "mustard",
        "ketchup", "mayonnaise", "vinegar", "worcestershire", "sriracha", "tabasco", "pesto", "harissa", "miso", "tahini",
        "sal", "pimenta", "pimentao doce", "colorau", "cominhos", "canela", "noz moscada", "acafrao", "caril", "oregaos",
        "louro", "baunilha", "caldo", "molho de soja", "mostarda", "maionese", "vinagre", "piri piri", "garam masala", "spice",
    ),
    Aisle.PANTRY to setOf(
        "flour", "sugar", "rice", "pasta", "spaghetti", "penne", "noodle", "oat", "oats", "lentil", "chickpea", "bean", "beans",
        "tinned", "canned", "tin", "can", "passata", "tomato paste", "tomato puree", "chopped tomatoes", "stock", "broth",
        "oil", "olive oil", "honey", "syrup", "jam", "peanut butter", "cocoa", "chocolate", "baking powder", "baking soda",
        "bicarbonate", "yeast", "cornflour", "cornstarch", "breadcrumbs", "couscous", "quinoa", "bulgur", "nuts", "almond",
        "walnut", "cashew", "raisin", "seeds", "coconut milk", "cereal", "crackers", "tuna",
        "farinha", "acucar", "arroz", "massa", "esparguete", "aveia", "lentilhas", "grao", "feijao", "polpa de tomate",
        "concentrado de tomate", "azeite", "oleo", "mel", "compota", "cacau", "fermento", "pao ralado", "cuscuz", "amendoa",
        "noz", "nozes", "caju", "passas", "sementes", "leite de coco", "atum", "enlatado",
    ),
    Aisle.DAIRY to setOf(
        "milk", "butter", "cheese", "cream", "yoghurt", "yogurt", "egg", "eggs", "creme fraiche", "mascarpone", "ricotta",
        "mozzarella", "parmesan", "feta", "cheddar", "quark", "skyr", "kefir",
        "leite", "manteiga", "queijo", "natas", "iogurte", "ovo", "ovos", "requeijao",
    ),
    Aisle.MEAT to setOf(
        "chicken", "beef", "pork", "lamb", "mince", "minced", "bacon", "ham", "sausage", "chorizo", "turkey", "duck",
        "steak", "fillet", "fish", "salmon", "cod", "prawn", "prawns", "shrimp", "mussels", "clams", "squid", "octopus", "tofu",
        "frango", "vaca", "novilho", "porco", "borrego", "carne", "picada", "toucinho", "presunto", "fiambre", "salsicha",
        "chourico", "peru", "pato", "bife", "lombo", "peixe", "salmao", "bacalhau", "camarao", "mexilhao", "ameijoas", "lulas",
        "polvo", "pescada", "dourada", "robalo", "sardinha",
    ),
    Aisle.BAKERY to setOf(
        "bread", "baguette", "loaf", "roll", "rolls", "bun", "buns", "tortilla", "wrap", "wraps", "pitta", "pita", "naan",
        "croissant", "brioche", "sourdough", "pao", "broa", "bolo", "tortilhas",
    ),
    Aisle.DRINKS to setOf(
        "wine", "beer", "juice", "sparkling water", "soda", "coffee", "tea", "vinho", "cerveja", "sumo", "cafe", "cha",
    ),
    Aisle.HOUSEHOLD to setOf(
        "foil", "cling film", "baking paper", "paper towel", "kitchen roll", "detergent", "soap", "bin bags",
        "papel de aluminio", "pelicula", "papel vegetal", "papel de cozinha", "detergente", "sabao",
    ),
    Aisle.PRODUCE to setOf(
        "apple", "banana", "lemon", "lime", "orange", "berries", "strawberry", "blueberry", "raspberry", "grape", "pear",
        "peach", "mango", "pineapple", "avocado", "tomato", "tomatoes", "potato", "sweet potato", "onion", "shallot", "garlic",
        "ginger", "carrot", "celery", "leek", "courgette", "zucchini", "aubergine", "eggplant", "red pepper", "green pepper", "yellow pepper", "bell pepper",
        "lemon juice", "lime juice", "lemon zest",
        "chilli", "chili", "cucumber", "lettuce", "spinach", "kale", "cabbage", "broccoli", "cauliflower", "mushroom",
        "mushrooms", "peas", "green beans", "corn", "pumpkin", "squash", "beetroot", "radish", "rocket", "herbs", "parsley",
        "coriander", "cilantro", "basil", "mint", "thyme", "rosemary", "dill", "chives", "spring onion", "scallion", "fruit",
        "maca", "laranja", "limao", "lima", "morango", "mirtilo", "framboesa", "uva", "pera", "pessego", "manga", "ananas",
        "abacate", "tomate", "batata", "batata doce", "cebola", "chalota", "alho", "gengibre", "cenoura", "aipo", "alho frances",
        "curgete", "beringela", "pimento", "malagueta", "pepino", "alface", "espinafres", "couve", "brocolos", "cogumelos",
        "ervilhas", "feijao verde", "milho", "abobora", "beterraba", "rabanete", "rucula", "salsa", "coentros", "manjericao",
        "hortela", "tomilho", "alecrim", "endro", "cebolinho", "fruta", "legumes",
    ),
)

/** Every word of [AISLE_WORDS]: a phrase of several words ("tomato paste") before any single word ("tomato"). */
private val PHRASES: List<Pair<Aisle, String>> =
    AISLE_WORDS.flatMap { (aisle, words) -> words.map { aisle to it } }.sortedByDescending { it.second.count { ch -> ch == ' ' } }

/** The aisle [name] most likely sits in; [Aisle.OTHER] when no word gives it away. */
fun guessAisle(name: String): Aisle {
    val plain = " " + stripAccents(name.lowercase()).replace(NOT_A_WORD, " ").trim() + " "
    val singular = " " + matchKey(name) + " "
    for ((aisle, word) in PHRASES) {
        val padded = " $word "
        if (padded in plain || padded in singular) return aisle
    }
    return Aisle.OTHER
}
