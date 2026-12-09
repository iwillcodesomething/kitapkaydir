package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.Category
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CatalogQualityTest {
    private val rule = CatalogQualityRules
    private fun rows(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }

    private fun csv(line: String): List<String> {
        val fields=mutableListOf<String>();val s=StringBuilder();var quoted=false;var i=0
        while(i<line.length){
            val c=line[i++]
            if(c=='"' && quoted && i<line.length && line[i]=='"'){s.append('"');i++}
            else if(c=='"')quoted=!quoted
            else if(c==',' && !quoted){fields.add(s.toString());s.clear()}
            else s.append(c)
        }
        require(!quoted);fields.add(s.toString());return fields
    }

    private fun exceptions(): Map<String,CatalogQualityRules.Exception> {
        val lines=File("../tools/catalog/curation.csv").readLines().filter{it.isNotBlank()&&!it.startsWith("#")}
        val head=csv(lines.first())
        return lines.drop(1).map{head.zip(csv(it)).toMap()}.filter{it["same_title_ok"]=="1"}.associate{
            it.getValue("wikidata_id") to CatalogQualityRules.Exception(it.getValue("title_tr"),it.getValue("not"))
        }
    }

    @Test
    fun `katalog kalite kapilari`() {
        val context=ApplicationProvider.getApplicationContext<Application>()
        val catalog=requireNotNull(CatalogInstaller.readAsset(context))
        val bytes=CatalogInstaller.ASSET_NAMES.firstNotNullOfOrNull { name ->
            runCatching { context.assets.open(name).use{it.readBytes()} }.getOrNull()
        } ?: error("Katalog bulunamadı")
        val gz=bytes.size>2 && bytes[0]==0x1f.toByte() && bytes[1]==0x8b.toByte()
        val raw=if(gz)GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use{it.readText()} else String(bytes,Charsets.UTF_8)
        val books=rows(JSONObject(raw).getJSONArray("books"))
        val duplicates=rule.duplicates(books)
        val exceptions=exceptions()
        val titles=books.filter{rule.titleProblem(it,exceptions)}
        val canon=books.filter{it.optString("id").startsWith("Q")}.groupBy{rule.compact(it.optString("title"))}
        val authors=books.filter{rule.suspiciousAuthor(it,canon[rule.compact(it.optString("title"))].orEmpty())}
        val irrelevant=books.filter{rule.irrelevant(it)}
        val missingEvidence=books.count{it.optJSONObject("titleEvidence")==null || it.optJSONArray("originalTitles")==null ||
            it.opt("originalTurkish") !is Boolean || it.optJSONArray("qualitySubjects")==null}
        val invalidPages=catalog.books.count{b->b.pages?.let{it !in 12..2500 || (it<50 && b.category!="cocuk")}==true}
        val invalidOther=catalog.books.count{b->
            b.category !in Category.entries.map{it.id} || (b.description==null && b.coverId==null) ||
                (b.audience!=null && b.audience !in setOf("cocuk","genc","yetiskin")) || (b.minAge?.let{it !in 1..20}==true)
        }
        val report=buildString {
            appendLine("# Katalog kalite raporu (Android asset)")
            appendLine("- Yinelenen eser (katlanmış ad+soyad, ≤2): ${duplicates.size}")
            appendLine("- Türkçe olmayan/özgün adla aynı doğrulanmamış başlık: ${titles.size}")
            appendLine("- Yazarsız/rol karışmış yazar: ${authors.size}")
            appendLine("- Kapsam dışı kurgu dışı eser: ${irrelevant.size}")
            appendLine("- Ham başlık/özgün ad/konu kanıtı eksik: $missingEvidence")
            appendLine("- Geçersiz sayfa: $invalidPages")
            appendLine("- Geçersiz diğer alanlar: $invalidOther")
            duplicates.forEach{(a,b)->appendLine("- Yinelenen: ${a.getString("id")} / ${b.getString("id")}: ${a.getString("title")} — ${b.getString("title")}")}
            titles.forEach{appendLine("- Başlık: ${it.getString("id")} ${it.getString("title")}")}
            authors.forEach{appendLine("- Yazar: ${it.getString("id")} ${it.getString("author")}")}
            irrelevant.forEach{appendLine("- Kapsam dışı: ${it.getString("id")} ${it.getString("title")}")}
        }
        File("build/outputs/screenshots/katalog-kalite-raporu.md").apply{parentFile?.mkdirs()}.writeText(report)
        assertTrue(report,duplicates.isEmpty()&&titles.isEmpty()&&authors.isEmpty()&&irrelevant.isEmpty()&&missingEvidence+invalidPages+invalidOther==0)
    }

    @Test
    fun `moderatorun gercek ornekleri ve ayri ciltler`() {
        val f=JSONObject(File("../tools/catalog/quality_fixtures.json").readText())
        val pairs=f.getJSONArray("duplicatePairs")
        for(i in 0 until pairs.length()){
            val pair=pairs.getJSONArray(i);val wd=pair.getJSONObject(0);val other=pair.getJSONObject(1)
            assertTrue(rule.sameWork(wd,other))
            assertEquals(wd.getString("id"),rule.duplicates(listOf(other,wd)).single().first.getString("id"))
        }
        val distinct=f.getJSONArray("distinctPairs")
        for(i in 0 until distinct.length()){
            val pair=distinct.getJSONArray(i)
            assertFalse(rule.sameWork(pair.getJSONObject(0),pair.getJSONObject(1)))
        }
        rows(f.getJSONArray("foreignTitles")).forEach{assertTrue(rule.titleProblem(it,emptyMap()))}
        rows(f.getJSONArray("bilingualTitles")).forEach {
            val record=it.getJSONObject("record")
            assertTrue(rule.titleProblem(record,emptyMap()))
            assertEquals(it.getString("expected"),rule.turkishPart(record.getString("title")))
            record.put("title",it.getString("expected"))
            assertFalse(rule.titleProblem(record,emptyMap()))
        }
        assertFalse(rule.englishTitle("Âlemden Allah'a"))
        assertTrue(rule.englishTitle("My Father"))
        assertTrue(rule.englishTitle("A New Story"))
        val authors=rows(f.getJSONArray("authorCorruption"))
        assertTrue(rule.suspiciousAuthor(authors[1],listOf(authors[0])))
        assertFalse(rule.suspiciousAuthor(authors[0],listOf(authors[0])))
        rows(f.getJSONArray("irrelevant")).forEach{assertTrue(rule.irrelevant(it))}
        assertTrue(rule.titleProblem(JSONObject("""{"id":"Q1","title":"Untranslated","titleSource":"ol-tr-baski","originalTitles":["Untranslated"],"originalTurkish":false}"""),emptyMap()))
        val allowed=mapOf("Q1" to CatalogQualityRules.Exception("Hamlet","Doğrulanmış özel ad"))
        assertFalse(rule.titleProblem(JSONObject("""{"id":"Q1","title":"Hamlet","titleSource":"wikidata-tr","originalTitles":["Hamlet"]}"""),allowed))
    }
}
