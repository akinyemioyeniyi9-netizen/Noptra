package com.skime.research
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentPolicyTest {
    @Test fun formats() {
        for(ext in listOf("PDF","ppt","pptx","pps","ppsx","doc","docx","xls","xlsx","csv","odt","odp","ods","txt","rtf","md"))assertTrue(ext,DocumentPolicy.supports(ext))
        for(ext in listOf("exe","html","zip","js",""))assertFalse(ext,DocumentPolicy.supports(ext))
        assertEquals("application/pdf",DocumentPolicy.mime("PDF"))
        assertEquals("Presentation",DocumentPolicy.label("PPTX"))
        assertEquals(listOf("ppt/slides/slide2.xml","ppt/slides/slide10.xml"),DocumentPolicy.orderedSlidePaths(listOf("ppt/slides/slide10.xml","ppt/slides/slide2.xml","ppt/slides/slide0.xml","ppt/slides/_rels/slide2.xml.rels")))
    }
    private fun fixture(ext:String,parts:Map<String,String>,test:(File)->Unit){
        val file=File.createTempFile("skime-doc-test","."+ext)
        try{
            ZipOutputStream(file.outputStream()).use{zip->parts.forEach{(name,value)->zip.putNextEntry(ZipEntry(name));zip.write(value.toByteArray());zip.closeEntry()}}
            test(file)
        }finally{file.delete()}
    }
    @Test fun docxTextAndSlideOrder(){
        fixture("docx",mapOf("word/document.xml" to "<w:document xmlns:w='urn:word'><w:p><w:r><w:t>Skime document</w:t></w:r></w:p></w:document>")){assertEquals(listOf("Skime document"),documentSections(it))}
        fixture("pptx",mapOf("ppt/slides/slide10.xml" to "<a:p xmlns:a='urn:drawing'><a:t>Ten</a:t></a:p>","ppt/slides/slide2.xml" to "<a:p xmlns:a='urn:drawing'><a:t>Two</a:t></a:p>")){assertEquals(listOf("Two","Ten"),documentSections(it))}
    }
    @Test fun rejectsExternalEntities(){
        fixture("docx",mapOf("word/document.xml" to "<!DOCTYPE d [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><d><t>&x;</t></d>")){
            assertTrue(runCatching{documentSections(it)}.isFailure)
        }
    }
}
