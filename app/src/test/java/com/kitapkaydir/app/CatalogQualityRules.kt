package com.kitapkaydir.app

import com.kitapkaydir.app.domain.Search
import org.json.JSONObject
import java.text.Normalizer

/** Asset'in ham başlık/özgün ad/yazar alanlarını denetler; titleSource etiketi tek başına yeterli değildir. */
internal object CatalogQualityRules {
    private val suffixes = "fils pere jr sr junior senior ii iii".split(' ').toSet()
    private val english = "the of and with from for into how who what why where between under over about queen story stories book books adventure adventures tales secret habits build break freedom apprentice league day days world english translation".split(' ').toSet()
    private val turkish = "ve bir iki uc dort bes alti yedi sekiz dokuz on icin ile ya da veya kitap kitabi roman romani cocuk cocuklar dunya hayat hayati ask sevgi ev evi yol yolu deniz denizi tarih tarihi zaman insani insan insanlar kucuk buyuk kara beyaz son yeni eski anne baba kardes kardesler gun gunde gecesi geceleri ders dersler oyun oyunlari okul turkiye turk sir sirri dedektif dedektifler adasi bilim felsefe gelisim aliskanlik aliskanliklar atomik kadin kadinlar toplumu turkce hayatinda yapma hakkinda olan olarak nasil neden ne degil yazar".split(' ').toSet()
    private val strongEnglish = setOf("the","of","and","with","from","for","how","who","what","why")
    private val titleSources = setOf("wikidata-tr","ol-tr-baski","kiyas","curation")
    private val role = Regex("\\b(ceviren|cevirmen|translator|translated by|editor|edited by|duzenleyen|uyarlayan|adapter)\\b")
    private val outOfScope = Regex("\\b(pop stars?|pop music|popular music|rock music|celebrity|celebrities|musicians?|singers?|film actors?|television actors?|fashion models?|show business)\\b")
    private val number = Regex("\\d+|(?<![A-Za-z])(?:VIII|VII|VI|IV|III|II|IX|X|V|I)(?![A-Za-z])")
    private val trChars = Regex("[çğıöşüÇĞİÖŞÜ]")
    private val strongTr = Regex("[ğışİĞŞ]")
    fun compact(s: String) = Search.fold(s).filter { it.isLetterOrDigit() }
    private fun words(s: String) = Search.fold(s).split(' ').filter { it.isNotBlank() }.toSet()
    private fun surnames(author: String): Set<String> = author.split(',', ';', '|').mapNotNull { name ->
        Search.fold(name).split(' ').filter { it.isNotBlank() }.dropLastWhile { it in suffixes }.lastOrNull()
    }.toSet()
    private fun authorTokens(a: String) = words(a).filter { it.length >= 3 && it !in suffixes }.toSet()
    private fun list(b: JSONObject, key: String): List<String> {
        val a = b.optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    }

    private fun mainTitle(t:String)=t.split(Regex(":|\\s+-\\s+|=|/|\\("),limit=2).first().trim()
    private val seriesTitles=Regex("^(harry potter|percy jackson|vampir gunlukleri|tilsim|atesten kanatlar|savasci kediler|pati kedi|yayazula|cuceler|tanrica kizlar|cherub|cevrimici kiz|disney yeni nesil|isadora moon|zogi|kerem ile minik canavarlar|mankafalar cetesi|asteriks|midilli tutkunu prenses|alfred kropp|ferrari ?sini satan bilge)\\b")
    private fun seriesMarked(b:JSONObject)=b.optString("series").let{it.isNotBlank()&&it!="null"} ||
        (!b.isNull("seriesIndex")) || seriesTitles.containsMatchIn(Search.fold(b.optString("title")))
    fun titleEquivalent(a: String,b: String): Boolean {
        val x=compact(mainTitle(a)); val y=compact(mainTitle(b))
        if(x.isBlank() || y.isBlank()) return false
        if(number.findAll(a).map{it.value}.toList() != number.findAll(b).map{it.value}.toList()) return false
        return x==y || minOf(x.length,y.length)>=6 && (x.startsWith(y)||y.startsWith(x)||Search.distance(x,y)<=2)
    }

    fun sameWork(a: JSONObject,b: JSONObject): Boolean {
        if(a.getString("id")==b.getString("id"))return true
        val ta=a.getString("title"); val tb=b.getString("title")
        if(!a.isNull("seriesIndex")&&!b.isNull("seriesIndex")&&a.optInt("seriesIndex")!=b.optInt("seriesIndex"))return false
        if(number.findAll(ta).map{it.value}.toList()!=number.findAll(tb).map{it.value}.toList())return false
        if((seriesMarked(a)||seriesMarked(b))&&compact(ta)!=compact(tb))return false
        val aa=a.getString("author");val ab=b.getString("author")
        val sa=surnames(aa);val sb=surnames(ab)
        val originals=list(a,"originalTitles").map{compact(mainTitle(it))}.toSet().intersect(list(b,"originalTitles").map{compact(mainTitle(it))}.toSet())-setOf("")
        if(sa.intersect(sb).isNotEmpty() && (titleEquivalent(ta,tb)||originals.isNotEmpty()))return true
        if(compact(mainTitle(ta))==compact(mainTitle(tb)) && sa.any { x -> sb.any{y -> minOf(x.length,y.length)>=5 && Search.distance(x,y)<=2} })return true
        return compact(ta)==compact(tb) && authorTokens(aa).intersect(authorTokens(ab)).size>=2
    }

    fun duplicates(books: List<JSONObject>): List<Pair<JSONObject,JSONObject>> {
        val bySurname=mutableMapOf<String,MutableList<JSONObject>>()
        val byTitle=mutableMapOf<String,MutableList<JSONObject>>()
        val byId=mutableMapOf<String,JSONObject>()
        val result=mutableListOf<Pair<JSONObject,JSONObject>>()
        val sorted=books.sortedWith(compareBy<JSONObject>{!it.getString("id").startsWith("Q")}
            .thenByDescending{it.optInt("popularity")}.thenBy{it.getString("id")})
        for(b in sorted){
            val id=b.getString("id"); val author=b.getString("author"); val t=compact(mainTitle(b.getString("title")))
            val candidates=surnames(author).flatMap{bySurname[it].orEmpty()}+byTitle[t].orEmpty()+listOfNotNull(byId[id])
            val match=candidates.distinctBy{it.getString("id")}.firstOrNull{sameWork(it,b)}
            if(match!=null){result.add(match to b);continue}
            surnames(author).forEach{bySurname.getOrPut(it){mutableListOf()}.add(b)}
            byTitle.getOrPut(t){mutableListOf()}.add(b);byId[id]=b
        }
        return result
    }

    private fun turkishSignal(t: String) = trChars.containsMatchIn(t) || words(t).intersect(turkish).isNotEmpty()
    fun englishTitle(raw: String): Boolean {
        val t=Normalizer.normalize(raw,Normalizer.Form.NFC)
        if(Regex("(?<![\\w'’])(the|of|and|my|a|an)(?![\\w'’])",RegexOption.IGNORE_CASE).containsMatchIn(t)&&!trChars.containsMatchIn(t))return true
        val w=words(t);val marks=w.intersect(english)
        if(marks.isEmpty())return false
        val meaningful=w.intersect(turkish)-setOf("anne","on")
        if(w.intersect(strongEnglish).isNotEmpty() && meaningful.isEmpty() && !trChars.containsMatchIn(t))return true
        if(turkishSignal(t) && !Search.fold(t).startsWith("the ") && marks.size<2)return false
        return !turkishSignal(t)||marks.size>=2
    }

    fun turkishPart(raw:String):String {
        val t=Normalizer.normalize(raw,Normalizer.Form.NFC)
        val parts=t.split(Regex("\\s*[=/]\\s*")).filter{it.isNotBlank()}
        val tr=parts.filter{!englishTitle(it)&&turkishSignal(it)}
        return if(parts.size>=2 && tr.size==1 && parts.any{englishTitle(it)})tr.single().trim() else t.trim()
    }

    data class Exception(val title: String,val reason: String)
    fun titleProblem(b: JSONObject, exceptions: Map<String,Exception>): Boolean {
        val t=Normalizer.normalize(b.optString("title"),Normalizer.Form.NFC);val id=b.optString("id")
        if(compact(t).isBlank() || b.optString("titleSource") !in titleSources)return true
        val evidence=b.optJSONObject("titleEvidence")
        if(evidence!=null && (evidence.optString("source")!=b.optString("titleSource") ||
            compact(evidence.optString("label"))!=compact(t)))return true
        val allowed=exceptions[id]
        if(allowed!=null && allowed.reason.isNotBlank() && compact(allowed.title)==compact(t))return false
        if(turkishPart(t)!=t||englishTitle(t))return true
        val strong=strongTr.containsMatchIn(t) || (words(t).intersect(turkish)-setOf("anne","on")).isNotEmpty()
        if(!b.optBoolean("originalTurkish",false) && !strong &&
            list(b,"originalTitles").any{compact(it)==compact(t) || (':' in it && compact(it.substringBefore(':'))==compact(t))})return true
        val letters=t.filter{it.isLetter()}
        return letters.isNotEmpty() && letters.count{Character.UnicodeScript.of(it.code)!=Character.UnicodeScript.LATIN}>letters.length/2
    }

    fun suspiciousAuthor(b: JSONObject, canonical: List<JSONObject> = emptyList()): Boolean {
        val a=b.optString("author")
        if(compact(a).isBlank() || a.matches(Regex("Q[0-9]+")) || role.containsMatchIn(Search.fold(a)))return true
        if(!b.optString("id").startsWith("ol:"))return false
        return canonical.any { wd ->
            wd.optString("id").startsWith("Q") && compact(wd.optString("title"))==compact(b.optString("title")) &&
                authorTokens(a).intersect(authorTokens(wd.optString("author"))).size>=2 &&
                surnames(a).intersect(surnames(wd.optString("author"))).isEmpty()
        }
    }

    fun irrelevant(b: JSONObject): Boolean {
        val t=Search.fold(b.optString("title"))
        if(Regex("\\b(queen of pop|king of pop|pop star|pop yildizi)\\b").containsMatchIn(t))return true
        return b.optString("category") in setOf("tarih","gelisim","bilim","felsefe") &&
            outOfScope.containsMatchIn(list(b,"qualitySubjects").joinToString(" "){Search.fold(it)})
    }
}
