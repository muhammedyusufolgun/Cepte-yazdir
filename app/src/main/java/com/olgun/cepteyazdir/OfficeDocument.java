package com.olgun.cepteyazdir;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;

final class OfficeDocument {
    static final String DOCX="application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    static final String DOC="application/msword";
    static final String XLSX="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    static final String XLS="application/vnd.ms-excel";
    static String resolveMime(String mime,String name) {
        if(name.endsWith(".docx")) return DOCX;
        if(name.endsWith(".doc")) return DOC;
        if(name.endsWith(".xlsx")) return XLSX;
        if(name.endsWith(".xls")) return XLS;
        return isWord(mime)||isExcel(mime)?mime:null;
    }
    static boolean isWord(String mime) { return DOCX.equals(mime)||DOC.equals(mime); }
    static boolean isExcel(String mime) { return XLSX.equals(mime)||XLS.equals(mime); }
    static final class Sheet {
        final String name;
        final TreeMap<Integer,TreeMap<Integer,String>> rows=new TreeMap<>();
        Sheet(String name){this.name=name;}
    }
    String wordText="";
    final ArrayList<Sheet> sheets=new ArrayList<>();
    private int chars, cells;
    private static final int MAX_CHARS=2_000_000;
    private void add(Sheet sheet,int row,int col,String value) throws IOException {
        if(value==null||value.isEmpty())return;
        chars+=value.length();
        if(++cells>40000||chars>MAX_CHARS||row<0||col<0||row>=1048576||col>=16384)
            throw new IOException("Excel belgesi çok büyük");
        sheet.rows.computeIfAbsent(row,k->new TreeMap<>()).put(col,value);
    }
    private void word(String value) throws IOException {
        if(value.length()>MAX_CHARS)throw new IOException("Word belgesi çok büyük");
        wordText=value;
    }
    static OfficeDocument read(File file,String mime,Runnable check) throws Exception {
        OfficeDocument out=new OfficeDocument();
        if(DOC.equals(mime)){
            try(InputStream in=new FileInputStream(file);HWPFDocument doc=new HWPFDocument(in);WordExtractor extractor=new WordExtractor(doc)){
                check.run();out.word(extractor.getText());check.run();
            }
        } else if(XLS.equals(mime)){
            try(InputStream in=new FileInputStream(file);HSSFWorkbook book=new HSSFWorkbook(in)){
                DataFormatter format=new DataFormatter(Locale.getDefault());
                format.setUseCachedValuesForFormulaCells(true);
                for(int i=0;i<book.getNumberOfSheets();i++){
                    check.run();
                    if(book.isSheetHidden(i)||book.isSheetVeryHidden(i))continue;
                    org.apache.poi.ss.usermodel.Sheet source=book.getSheetAt(i);
                    Sheet sheet=new Sheet(source.getSheetName());out.sheets.add(sheet);
                    for(Row row:source)for(Cell cell:row){
                        check.run();out.add(sheet,row.getRowNum(),cell.getColumnIndex(),format.formatCellValue(cell));
                    }
                }
            }
        } else {
            try(ZipFile zip=new ZipFile(file)){
                if(zip.size()>4096)throw new IOException("Too many ZIP entries");
                if(DOCX.equals(mime))out.readWord(zip,check);
                else if(XLSX.equals(mime))out.readExcel(zip,check);
                else throw new IOException("Desteklenmeyen Office biçimi");
            }
        }
        return out;
    }
    private static final class Part implements Closeable {
        final InputStream stream;
        final XmlPullParser xml;
        final Runnable check;
        Part(ZipFile zip,String path,Runnable check) throws Exception {
            this.check=check;
            ZipEntry entry=zip.getEntry(path);
            if(entry==null||entry.getSize()>48_000_000)throw new IOException("Office bölümü eksik veya çok büyük");
            stream=new FilterInputStream(zip.getInputStream(entry)){
                long count=0;
                void limit(int n)throws IOException{if(n>0&&(count+=n)>48_000_000)throw new IOException("Office bölümü çok büyük");}
                @Override public int read()throws IOException{int n=in.read();limit(n<0?0:1);return n;}
                @Override public int read(byte[] b,int o,int l)throws IOException{int n=in.read(b,o,l);limit(n);return n;}
            };
            try {
                XmlPullParserFactory factory;
                try { factory=XmlPullParserFactory.newInstance(); }
                catch(org.xmlpull.v1.XmlPullParserException missing) {
                    factory=XmlPullParserFactory.newInstance("org.kxml2.io.KXmlParser,org.kxml2.io.KXmlSerializer",OfficeDocument.class);
                }
                factory.setNamespaceAware(true);
                xml=factory.newPullParser();
                // DTD processing is disabled by default. Reject any DTD token during parsing.
                xml.setInput(stream,null);
            } catch(Exception e){stream.close();throw e;}
        }
        int next()throws Exception{
            check.run();
            int event=xml.nextToken();
            if(event==XmlPullParser.DOCDECL||(event==XmlPullParser.ENTITY_REF&&xml.getText()==null))
                throw new IOException("Unsupported XML entity");
            return event;
        }
        String attr(String name){for(int i=0;i<xml.getAttributeCount();i++)if(name.equals(xml.getAttributeName(i)))return xml.getAttributeValue(i);return null;}
        String content()throws Exception{
            StringBuilder b=new StringBuilder();int depth=xml.getDepth(),e;
            while((e=next())!=XmlPullParser.END_DOCUMENT){
                if(e==XmlPullParser.END_TAG&&xml.getDepth()==depth)break;
                if(e==XmlPullParser.TEXT||e==XmlPullParser.CDSECT||e==XmlPullParser.ENTITY_REF){
                    if(xml.getText()!=null)b.append(xml.getText());
                    if(b.length()>MAX_CHARS)throw new IOException("Text too long");
                }
            }
            return b.toString();
        }
        @Override public void close()throws IOException{stream.close();}
    }
    private void readWord(ZipFile zip,Runnable check)throws Exception{
        StringBuilder b=new StringBuilder();
        try(Part p=new Part(zip,"word/document.xml",check)){
            int event;
            while((event=p.next())!=XmlPullParser.END_DOCUMENT){
                if(event!=XmlPullParser.START_TAG&&event!=XmlPullParser.END_TAG)continue;
                String n=p.xml.getName(),ns=p.xml.getNamespace();
                if(ns==null||!ns.contains("wordprocessingml"))continue;
                if(event==XmlPullParser.START_TAG){
                    if("t".equals(n))b.append(p.content());
                    else if("tab".equals(n))b.append("    ");
                    else if("br".equals(n)||"cr".equals(n))b.append('\n');
                } else if(event==XmlPullParser.END_TAG){
                    if("p".equals(n)||"tr".equals(n))b.append('\n');
                    else if("tc".equals(n))b.append("  |  ");
                }
                if(b.length()>MAX_CHARS)throw new IOException("Word belgesi çok büyük");
            }
        }
        word(b.toString());
    }
    private static String path(String target)throws IOException{
        if(target==null||target.contains("\\")||target.contains(":"))throw new IOException("Invalid relationship");
        String path=target.startsWith("/")?target.substring(1):"xl/"+target;
        for(String part:path.split("/"))if(part.equals("..")||part.equals("."))throw new IOException("Invalid relationship");
        if(!path.startsWith("xl/"))throw new IOException("Invalid worksheet path");
        return path;
    }
    private void readExcel(ZipFile zip,Runnable check)throws Exception{
        Map<String,String> rels=new HashMap<>();
        try(Part p=new Part(zip,"xl/_rels/workbook.xml.rels",check)){
            int event;while((event=p.next())!=XmlPullParser.END_DOCUMENT)
                if(event==XmlPullParser.START_TAG&&"Relationship".equals(p.xml.getName())&&!"External".equals(p.attr("TargetMode"))){
                    String type=p.attr("Type");
                    if(type!=null&&type.endsWith("/worksheet"))rels.put(p.attr("Id"),path(p.attr("Target")));
                }
        }
        List<String> shared=new ArrayList<>();
        if(zip.getEntry("xl/sharedStrings.xml")!=null){
            try(Part p=new Part(zip,"xl/sharedStrings.xml",check)){
                StringBuilder item=null;int event,total=0;
                while((event=p.next())!=XmlPullParser.END_DOCUMENT){
                    String n=p.xml.getName();
                    if(event==XmlPullParser.START_TAG&&"si".equals(n))item=new StringBuilder();
                    else if(event==XmlPullParser.START_TAG&&"t".equals(n)&&item!=null)item.append(p.content());
                    else if(event==XmlPullParser.END_TAG&&"si".equals(n)&&item!=null){
                        total+=item.length();if(total>MAX_CHARS||shared.size()>=100000)throw new IOException("Too many strings");
                        shared.add(item.toString());item=null;
                    }
                }
            }
        }
        List<String[]> work=new ArrayList<>();
        try(Part p=new Part(zip,"xl/workbook.xml",check)){
            int event;while((event=p.next())!=XmlPullParser.END_DOCUMENT){
                if(event==XmlPullParser.START_TAG&&"sheet".equals(p.xml.getName())){
                    String state=p.attr("state");
                    if("hidden".equals(state)||"veryHidden".equals(state))continue;
                    String target=rels.get(p.attr("id"));
                    if(target==null)throw new IOException("Worksheet missing");
                    if(work.size()>=256)throw new IOException("Too many sheets");
                    work.add(new String[]{p.attr("name"),target});
                }
            }
        }
        for(String[] entry:work){
            Sheet sheet=new Sheet(entry[0]==null?"Sayfa":entry[0]);sheets.add(sheet);
            try(Part p=new Part(zip,entry[1],check)){
                int event,row=-1,col=0;
                while((event=p.next())!=XmlPullParser.END_DOCUMENT){
                    if(event!=XmlPullParser.START_TAG)continue;
                    if("row".equals(p.xml.getName())){String r=p.attr("r");row=r==null?row+1:Integer.parseInt(r)-1;col=0;}
                    else if("c".equals(p.xml.getName())){
                        String ref=p.attr("r"),type=p.attr("t");int actualRow=row,actualCol=col;
                        if(ref!=null){
                            int i=0,n=0;while(i<ref.length()&&ref.charAt(i)>='A'&&ref.charAt(i)<='Z'){n=n*26+ref.charAt(i++)-'A'+1;if(n>16384)throw new IOException("Invalid cell");}
                            actualCol=n-1;actualRow=Integer.parseInt(ref.substring(i))-1;
                        }
                        col=actualCol+1;
                        int depth=p.xml.getDepth();String value="",formula="";
                        while((event=p.next())!=XmlPullParser.END_DOCUMENT){
                            if(event==XmlPullParser.END_TAG&&p.xml.getDepth()==depth)break;
                            if(event==XmlPullParser.START_TAG){
                                String n=p.xml.getName();
                                if("v".equals(n)||"t".equals(n))value+=p.content();
                                else if("f".equals(n))formula=p.content();
                            }
                        }
                        if("s".equals(type)&&!value.isEmpty())value=shared.get(Integer.parseInt(value));
                        else if("b".equals(type))value="1".equals(value)?"TRUE":"FALSE";
                        if(value.isEmpty()&&!formula.isEmpty())value="="+formula;
                        add(sheet,actualRow,actualCol,value);
                    }
                }
            }
        }
    }
}
