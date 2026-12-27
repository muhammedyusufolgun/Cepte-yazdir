package com.olgun.cepteyazdir;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;

public class OfficeDocumentTest {
    private File zip(String... parts)throws Exception{
        File file=File.createTempFile("office-test",".zip");file.deleteOnExit();
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(file))){
            for(int i=0;i<parts.length;i+=2){out.putNextEntry(new ZipEntry(parts[i]));out.write(parts[i+1].getBytes(StandardCharsets.UTF_8));out.closeEntry();}
        }
        return file;
    }
    @Test public void docxText()throws Exception{
        File file=zip("word/document.xml","<w:document xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'><w:body><w:p><w:r><w:t>Merhaba Dünya &amp; Türkiye</w:t></w:r></w:p><w:p><w:r><w:t>İkinci paragraf</w:t></w:r></w:p></w:body></w:document>");
        OfficeDocument doc=OfficeDocument.read(file,OfficeDocument.DOCX,()->{});
        assertEquals("Merhaba Dünya & Türkiye\nİkinci paragraf\n",doc.wordText);
    }
    @Test public void xlsxCells()throws Exception{
        File file=zip("xl/workbook.xml","<workbook xmlns:r='http://schemas.openxmlformats.org/officeDocument/2006/relationships'><sheets><sheet name='Liste' r:id='rId1'/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels","<Relationships><Relationship Id='rId1' Type='http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet' Target='worksheets/sheet1.xml'/></Relationships>",
            "xl/sharedStrings.xml","<sst><si><t>Örnek</t></si></sst>",
            "xl/worksheets/sheet1.xml","<worksheet><sheetData><row r='3'><c r='A3' t='s'><v>0</v></c><c r='C3'><f>2+3</f><v>5</v></c><c r='D3' t='inlineStr'><is><t>Türkçe</t></is></c></row></sheetData></worksheet>");
        OfficeDocument doc=OfficeDocument.read(file,OfficeDocument.XLSX,()->{});
        assertEquals("Liste",doc.sheets.get(0).name);
        assertEquals("Örnek",doc.sheets.get(0).rows.get(2).get(0));
        assertEquals("5",doc.sheets.get(0).rows.get(2).get(2));
        assertEquals("Türkçe",doc.sheets.get(0).rows.get(2).get(3));
    }
    @Test public void legacyXls()throws Exception{
        File file=File.createTempFile("office-test",".xls");file.deleteOnExit();
        try(HSSFWorkbook book=new HSSFWorkbook();FileOutputStream out=new FileOutputStream(file)){
            org.apache.poi.ss.usermodel.Row row=book.createSheet("Deneme").createRow(0);row.createCell(0).setCellValue("Merhaba");row.createCell(1).setCellValue(42);book.write(out);
        }
        OfficeDocument doc=OfficeDocument.read(file,OfficeDocument.XLS,()->{});
        assertEquals("Merhaba",doc.sheets.get(0).rows.get(0).get(0));assertEquals("42",doc.sheets.get(0).rows.get(0).get(1));
    }
    @Test public void mimeSelection(){
        assertEquals(OfficeDocument.DOCX,OfficeDocument.resolveMime("application/octet-stream","a.docx"));
        assertEquals(OfficeDocument.XLS,OfficeDocument.resolveMime(null,"a.xls"));
        assertNull(OfficeDocument.resolveMime("application/zip","a.zip"));
    }
}
