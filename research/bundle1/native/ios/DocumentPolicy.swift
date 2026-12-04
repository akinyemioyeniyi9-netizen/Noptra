import Foundation

enum DocumentPolicy {
    static let extensions:Set<String> = ["pdf","ppt","pptx","pps","ppsx","doc","docx","xls","xlsx","csv","odt","odp","ods","txt","rtf","md"]
    static func supports(_ ext:String)->Bool { extensions.contains(ext.lowercased()) }
    static func label(_ ext:String)->String {
        switch ext.lowercased() {
        case "pdf": return "PDF"
        case "ppt","pptx","pps","ppsx","odp": return "Presentation"
        case "doc","docx","odt","rtf": return "Document"
        case "xls","xlsx","ods","csv": return "Spreadsheet"
        default:return "Text"
        }
    }
    static let textExtensions:Set<String> = ["txt","csv","md"]
}
