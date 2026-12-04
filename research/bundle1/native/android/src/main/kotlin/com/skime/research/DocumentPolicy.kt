package com.skime.research

internal object DocumentPolicy {
    val extensions=setOf("pdf","ppt","pptx","pps","ppsx","doc","docx","xls","xlsx","csv","odt","odp","ods","txt","rtf","md")
    val textExtensions=setOf("txt","csv","md")
    fun supports(ext:String)=ext.lowercase() in extensions
    fun label(ext:String)=when(ext.lowercase()){
        "pdf"->"PDF"
        "ppt","pptx","pps","ppsx","odp"->"Presentation"
        "doc","docx","odt","rtf"->"Document"
        "xls","xlsx","ods","csv"->"Spreadsheet"
        else->"Text"
    }
    fun mime(ext:String)=when(ext.lowercase()){
        "pdf"->"application/pdf"
        "ppt","pps"->"application/vnd.ms-powerpoint"
        "pptx"->"application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "ppsx"->"application/vnd.openxmlformats-officedocument.presentationml.slideshow"
        "doc"->"application/msword"
        "docx"->"application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls"->"application/vnd.ms-excel"
        "xlsx"->"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "odt"->"application/vnd.oasis.opendocument.text"
        "odp"->"application/vnd.oasis.opendocument.presentation"
        "ods"->"application/vnd.oasis.opendocument.spreadsheet"
        "rtf"->"application/rtf"
        "csv"->"text/csv"
        else->"text/plain"
    }
    fun orderedSlidePaths(names:List<String>):List<String> =
        names.filter{Regex("ppt/slides/slide[1-9][0-9]{0,6}\\.xml").matches(it)}
            .sortedBy{it.substringAfter("slide").substringAfter("slide").substringBefore(".xml").toIntOrNull() ?: Int.MAX_VALUE}
}
