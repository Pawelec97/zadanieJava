package com.pawelec97.catalog.generator;

import com.pawelec97.catalog.attribute.domain.AttributeType;
import java.util.Random;

/**
 * Nazwy ze słowników tematycznych: wyglądają jak w sklepie, ale są losowo łączone
 * (zadanie: „dane bez sensu, realistyczny rozkład”). Produkt „Czajnik” może trafić do „Książek”.
 * Marki to złożenia dwóch członów („Nord” + „lux”), więc nie pokrywają się z prawdziwymi firmami.
 */
final class NameGenerator {

    private static final String[] CATEGORIES = {
            "Elektronika", "Komputery", "Laptopy", "Tablety", "Smartfony", "Akcesoria", "Słuchawki",
            "Głośniki", "Telewizory", "Monitory", "Drukarki", "Aparaty", "Konsole", "Gry", "Książki",
            "Komiksy", "Muzyka", "Filmy", "Zabawki", "Klocki", "Puzzle", "Gry planszowe", "Dom", "Ogród",
            "Meble", "Krzesła", "Stoły", "Sofy", "Łóżka", "Szafy", "Regały", "Oświetlenie", "Lampy",
            "Dekoracje", "Tekstylia", "Pościel", "Ręczniki", "Dywany", "Zasłony", "Kuchnia", "Garnki",
            "Patelnie", "Noże", "Sztućce", "Naczynia", "Kubki", "AGD", "Lodówki", "Pralki", "Odkurzacze",
            "Ekspresy", "Czajniki", "Blendery", "Narzędzia", "Wiertarki", "Elektronarzędzia",
            "Materiały budowlane", "Farby", "Hydraulika", "Elektryka", "Sport", "Rowery", "Hulajnogi",
            "Fitness", "Turystyka", "Namioty", "Plecaki", "Śpiwory", "Wędkarstwo", "Pływanie", "Narty",
            "Moda", "Odzież damska", "Odzież męska", "Odzież dziecięca", "Obuwie", "Torebki", "Zegarki",
            "Biżuteria", "Okulary", "Kosmetyki", "Perfumy", "Pielęgnacja", "Makijaż", "Zdrowie",
            "Suplementy", "Dziecko", "Wózki", "Foteliki", "Zwierzęta", "Karma", "Akwarystyka",
            "Motoryzacja", "Opony", "Części samochodowe", "Biuro", "Artykuły piśmiennicze", "Papier",
            "Segregatory", "Kalendarze", "Instrumenty", "Gitary", "Perkusja", "Delikatesy", "Kawa",
            "Herbata", "Słodycze", "Przyprawy", "Napoje"};

    private static final String[] PRODUCTS = {
            "Czajnik", "Toster", "Mikser", "Blender", "Odkurzacz", "Żelazko", "Suszarka", "Lampa",
            "Kinkiet", "Żyrandol", "Krzesło", "Fotel", "Stół", "Biurko", "Regał", "Komoda", "Szafka",
            "Półka", "Sofa", "Poduszka", "Koc", "Kołdra", "Ręcznik", "Dywan", "Zasłona", "Garnek",
            "Patelnia", "Nóż", "Kubek", "Talerz", "Miska", "Dzbanek", "Termos", "Butelka", "Plecak",
            "Torba", "Walizka", "Portfel", "Kurtka", "Bluza", "Koszula", "Spodnie", "Sukienka", "Czapka",
            "Szalik", "Buty", "Sandały", "Zegarek", "Słuchawki", "Głośnik", "Mysz", "Klawiatura",
            "Monitor", "Laptop", "Tablet", "Smartfon", "Ładowarka", "Powerbank", "Kabel", "Router",
            "Kamera", "Aparat", "Drukarka", "Wiertarka", "Wkrętarka", "Szlifierka", "Młotek",
            "Poziomica", "Rower", "Hulajnoga", "Kask", "Namiot", "Śpiwór", "Karimata", "Latarka", "Piłka",
            "Rakieta", "Hantle", "Mata", "Klocki", "Puzzle", "Gra planszowa", "Książka", "Notes",
            "Długopis", "Kalendarz", "Gitara", "Krem", "Szampon", "Perfumy", "Kawa", "Herbata"};

    /** Człony marek: „Nord” + „lux” = „Nordlux”. 40 × 30 = 1200 marek. */
    private static final String[] BRAND_HEADS = {
            "Nord", "Terra", "Aqua", "Vita", "Lumi", "Sol", "Eko", "Astra", "Silva", "Urban", "Agro",
            "Medi", "Opti", "Flex", "Kraft", "Polar", "Delta", "Omega", "Alfa", "Nova", "Vero", "Primo",
            "Magna", "Fortis", "Bella", "Casa", "Domo", "Viva", "Zefir", "Lazur", "Iskra", "Kometa",
            "Sokół", "Orzeł", "Dąb", "Jodła", "Bałtyk", "Tatra", "Wisła", "Mazur"};

    private static final String[] BRAND_TAILS = {
            "tech", "lux", "form", "line", "pol", "mat", "vit", "flex", "star", "wave", "land", "max",
            "gard", "sport", "home", "craft", "med", "plast", "bud", "tex", "net", "ware", "fix",
            "light", "plus", "gen", "top", "eco", "pro", "mix"};

    private static final String[] INDUSTRIES = {
            "Elektronika", "Meble", "Tekstylia", "Kosmetyki", "Narzędzia", "Zabawki", "Ogród", "Sport",
            "Wyposażenie", "Oświetlenie", "Dystrybucja", "Handel"};

    private static final String[] LEGAL_FORMS = {
            "Sp. z o.o.", "S.A.", "Sp. j.", "Sp. k.", "Group", "GmbH", "Ltd.", "s.r.o."};

    /** Linie produktowe — część marki, serii i nazwy produktu. */
    private static final String[] LINES = {
            "Aurora", "Vento", "Classic", "Prime", "Comfort", "Studio", "Active", "Smart", "Elegance",
            "Basic", "Expert", "Family", "Junior", "Outdoor", "Retro", "Fusion", "Horizon", "Breeze",
            "Arctic", "Sahara", "Tundra", "Baltic", "Karpaty", "Vista", "Summit", "Pulse", "Zen", "Atlas",
            "Echo", "Spark", "Stone", "Forest", "Ocean", "Linea", "Mono", "Duo", "Trio", "Quattro",
            "Orbit", "Nimbus"};

    private static final String[] MODEL_WORDS = {"Pro", "Max", "Mini", "Lite", "Plus", "XL", "Air"};

    private static final String[] MODEL_LETTERS = {"S", "X", "M", "R", "T", "Z"};

    private static final String[] COUNTRIES = {
            "Polska", "Niemcy", "Czechy", "Słowacja", "Austria", "Szwajcaria", "Francja", "Włochy",
            "Hiszpania", "Portugalia", "Belgia", "Holandia", "Luksemburg", "Dania", "Szwecja", "Norwegia",
            "Finlandia", "Islandia", "Irlandia", "Wielka Brytania", "Estonia", "Łotwa", "Litwa", "Ukraina",
            "Mołdawia", "Rumunia", "Bułgaria", "Węgry", "Słowenia", "Chorwacja", "Serbia",
            "Bośnia i Hercegowina", "Czarnogóra", "Albania", "Macedonia Północna", "Grecja", "Cypr",
            "Malta", "Turcja", "Gruzja", "Armenia", "Kazachstan", "Uzbekistan", "Mongolia", "Chiny",
            "Japonia", "Korea Południowa", "Tajwan", "Wietnam", "Tajlandia", "Malezja", "Singapur",
            "Indonezja", "Filipiny", "Indie", "Pakistan", "Bangladesz", "Sri Lanka", "Nepal", "Kambodża",
            "Izrael", "Jordania", "Arabia Saudyjska", "Zjednoczone Emiraty Arabskie", "Katar", "Egipt",
            "Maroko", "Tunezja", "Etiopia", "Kenia", "Tanzania", "Nigeria", "Ghana", "Senegal",
            "Republika Południowej Afryki", "Namibia", "Madagaskar", "Stany Zjednoczone", "Kanada",
            "Meksyk", "Kostaryka", "Panama", "Kolumbia", "Ekwador", "Peru", "Boliwia", "Brazylia",
            "Paragwaj", "Urugwaj", "Argentyna", "Chile", "Australia", "Nowa Zelandia"};

    private static final String[] LANGUAGES = {
            "Polski", "Angielski", "Niemiecki", "Francuski", "Hiszpański", "Włoski", "Portugalski",
            "Niderlandzki", "Szwedzki", "Norweski", "Duński", "Fiński", "Estoński", "Łotewski", "Litewski",
            "Czeski", "Słowacki", "Węgierski", "Rumuński", "Bułgarski", "Grecki", "Turecki", "Ukraiński",
            "Chorwacki", "Serbski", "Słoweński", "Albański", "Irlandzki", "Islandzki", "Maltański",
            "Arabski", "Hebrajski", "Perski", "Hindi", "Bengalski", "Urdu", "Chiński", "Japoński",
            "Koreański", "Wietnamski", "Tajski", "Indonezyjski", "Malajski", "Suahili", "Esperanto",
            "Łacina", "Kataloński", "Baskijski"};

    private static final String[] COLORS = {
            "Czarny", "Biały", "Szary", "Grafitowy", "Srebrny", "Złoty", "Beżowy", "Brązowy", "Czerwony",
            "Bordowy", "Różowy", "Pomarańczowy", "Żółty", "Oliwkowy", "Zielony", "Miętowy", "Turkusowy",
            "Błękitny", "Niebieski", "Granatowy", "Fioletowy", "Liliowy", "Kremowy", "Miedziany", "Kawowy"};

    private static final String[] COLOR_FINISHES = {
            "matowy", "błyszczący", "perłowy", "metaliczny", "pastelowy", "satynowy", "neonowy"};

    private static final String[] MATERIALS = {
            "Bawełna", "Len", "Wełna", "Poliester", "Nylon", "Skóra naturalna", "Ekoskóra",
            "Stal nierdzewna", "Aluminium", "Mosiądz", "Miedź", "Drewno dębowe", "Drewno bukowe",
            "Drewno sosnowe", "Bambus", "Sklejka", "MDF", "Szkło hartowane", "Ceramika", "Porcelana",
            "Kamień", "Marmur", "Beton", "Silikon", "Guma", "Polipropylen", "ABS", "Karton", "Papier",
            "Korek"};

    private static final String[] MATERIAL_GRADES = {"z recyklingu", "premium", "klasy A", "klasy B"};

    private static final String[] TEXT_VALUES = {
            "Edycja limitowana", "Wersja podstawowa", "Zestaw startowy", "Pakiet rozszerzony",
            "Do użytku domowego", "Do użytku profesjonalnego", "Kolekcja wiosenna", "Kolekcja zimowa",
            "Model wystawowy", "Produkt ekologiczny", "Opakowanie zbiorcze", "Opakowanie prezentowe",
            "Montaż w zestawie", "Instrukcja w języku polskim", "Gwarancja producenta",
            "Gwarancja rozszerzona", "Seria premium", "Nowość", "Bestseller", "Polecany przez ekspertów",
            "Ręczne wykonanie", "Wymienne baterie", "Zasilanie sieciowe", "Zasilanie akumulatorowe",
            "Łatwe czyszczenie", "Można myć w zmywarce", "Odporność na zarysowania", "Kompaktowe wymiary",
            "Niska waga", "Cicha praca", "Energooszczędność", "Regulowana wysokość",
            "Antypoślizgowa podstawa", "Składana konstrukcja", "Uniwersalny rozmiar", "Bez BPA",
            "Materiał hipoalergiczny", "Certyfikat CE", "Wyprodukowano w UE", "Wodoodporna obudowa"};

    private static final String[] TEXT_ATTRIBUTES = {
            "Opis", "Zastosowanie", "Uwagi", "Wykończenie", "Oznaczenie", "Wersja", "Wzór", "Skład",
            "Cechy", "Instrukcja"};

    private static final String[] NUMBER_ATTRIBUTES = {
            "Waga", "Szerokość", "Wysokość", "Głębokość", "Długość", "Średnica", "Pojemność", "Moc",
            "Napięcie", "Grubość", "Gramatura", "Liczba elementów", "Czas pracy", "Temperatura pracy"};

    private static final String[] BOOLEAN_ATTRIBUTES = {
            "Wodoodporność", "Podświetlenie", "Regulacja", "Wymienność", "Ocieplenie", "Wzmocnienie",
            "Impregnacja", "Składanie"};

    /** Część produktu w dopełniaczu: „Waga” + „podstawy”. */
    private static final String[] PARTS = {
            "obudowy", "podstawy", "wkładu", "frontu", "uchwytu", "pokrowca", "ramy", "blatu",
            "nakładki", "wieka", "rączki", "osłony", "panelu", "korpusu", "siedziska", "oparcia",
            "podłokietnika", "nóżki", "zawiasu", "szuflady", "drzwiczek", "przycisku", "pokrętła",
            "wyświetlacza", "akumulatora", "zasilacza", "filtra", "dyszy", "ostrza", "kółka", "paska",
            "zamka", "kieszeni", "podeszwy", "cholewki", "kaptura", "rękawa", "kołnierza", "etui", "stojaka"};

    private static final String[] LANGUAGE_TARGETS = {
            "instrukcji", "opakowania", "interfejsu", "etykiety", "menu", "napisów", "lektora",
            "dokumentacji", "gwarancji", "aplikacji", "komunikatów", "klawiatury", "oprogramowania",
            "ulotki", "karty produktu"};

    private final Random random;

    NameGenerator(Random random) {
        this.random = random;
    }

    String category() {
        return pick(CATEGORIES);
    }

    /** Np. „Czajnik Nordlux Aurora X240”: rodzaj + marka, czasem linia i model. */
    String product() {
        StringBuilder sb = new StringBuilder(pick(PRODUCTS)).append(' ').append(brand());
        if (random.nextBoolean()) {
            sb.append(' ').append(pick(LINES));
        }
        if (random.nextBoolean()) {
            sb.append(' ').append(model());
        }
        return sb.toString();
    }

    String attribute(AttributeType type, String dictionaryName) {
        return switch (type) {
            case TEXT -> pick(TEXT_ATTRIBUTES) + " " + pick(PARTS);
            case NUMBER -> pick(NUMBER_ATTRIBUTES) + " " + pick(PARTS);
            case BOOLEAN -> pick(BOOLEAN_ATTRIBUTES) + " " + pick(PARTS);
            case DICTIONARY -> switch (dictionaryName) {
                case "Język" -> "Język " + pick(LANGUAGE_TARGETS);
                case "Kraj" -> "Kraj produkcji " + pick(PARTS);
                default -> dictionaryName + " " + pick(PARTS);
            };
        };
    }

    /** Kandydat na wartość słownika — unikalność sprawdza wywołujący. */
    String dictionaryValue(String dictionaryName) {
        return switch (dictionaryName) {
            case "Producent" -> brand() + " " + pick(INDUSTRIES) + " " + pick(LEGAL_FORMS);
            case "Marka" -> random.nextInt(4) == 0 ? brand() : brand() + " " + pick(LINES);
            case "Seria" -> pick(LINES) + " " + model();
            case "Kraj" -> pick(COUNTRIES);
            case "Język" -> pick(LANGUAGES);
            case "Kolor" -> random.nextInt(4) == 0 ? pick(COLORS) : pick(COLORS) + " " + pick(COLOR_FINISHES);
            case "Materiał" -> random.nextInt(4) == 0
                    ? pick(MATERIALS) : pick(MATERIALS) + " " + pick(MATERIAL_GRADES);
            default -> throw new IllegalArgumentException("Nieznany słownik: " + dictionaryName);
        };
    }

    String textValue() {
        return pick(TEXT_VALUES);
    }

    private String brand() {
        return pick(BRAND_HEADS) + pick(BRAND_TAILS);
    }

    /** „Pro” albo kod typu „X240”. */
    private String model() {
        return random.nextInt(3) == 0
                ? pick(MODEL_WORDS)
                : pick(MODEL_LETTERS) + (10 * (1 + random.nextInt(999)));
    }

    private String pick(String[] words) {
        return words[random.nextInt(words.length)];
    }
}
