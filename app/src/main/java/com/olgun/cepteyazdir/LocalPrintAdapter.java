package com.olgun.cepteyazdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.pdf.PrintedPdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs all document I/O off the UI thread; Android handles printer discovery and spooler transport. */
final class LocalPrintAdapter extends PrintDocumentAdapter {
    private final Context context;
    private final Uri uri;
    private final String name, mime;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private File pdfFile;
    private Bitmap image;
    private String text;
    private OfficeDocument office;
    private SpreadsheetPrintLayout spreadsheet;
    private StaticLayout textLayout;
    private final ArrayList<Integer> textPageLines = new ArrayList<>();
    private PrintAttributes attributes;
    private int pageCount;

    LocalPrintAdapter(Context context, Uri uri, String name, String mime) {
        this.context = context.getApplicationContext();
        this.uri = uri;
        this.name = name;
        this.mime = mime;
    }

    private boolean isPdf() { return "application/pdf".equals(mime); }
    private boolean isImage() { return mime != null && mime.startsWith("image/"); }

    @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                    CancellationSignal cancel, LayoutResultCallback callback,
                                    android.os.Bundle extras) {
        worker.execute(() -> {
            try {
                cancel.throwIfCanceled();
                attributes = newAttributes;
                if (isPdf()) {
                    preparePdf(cancel);
                    try (PdfRenderer renderer = openPdf()) { pageCount = renderer.getPageCount(); }
                } else if (isImage()) {
                    prepareImage(cancel);
                    pageCount = 1;
                } else if (OfficeDocument.isExcel(mime)) {
                    prepareOffice(cancel);
                    PrintedPdfDocument doc=new PrintedPdfDocument(context,newAttributes);
                    try {
                        spreadsheet=new SpreadsheetPrintLayout(office,doc.getPageContentRect(),cancel::throwIfCanceled);
                        pageCount=spreadsheet.size();
                    } finally { doc.close(); }
                } else {
                    if(OfficeDocument.isWord(mime)){prepareOffice(cancel);text=office.wordText;}
                    else prepareText(cancel);
                    layoutText(newAttributes);
                    pageCount = textPageLines.size()-1;
                }
                if (pageCount < 1) throw new IOException("Boş belge");
                cancel.throwIfCanceled();
                String printName = name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") ? name : name + ".pdf";
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(printName)
                        .setContentType(isImage() ? PrintDocumentInfo.CONTENT_TYPE_PHOTO : PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pageCount).build();
                callback.onLayoutFinished(info,!newAttributes.equals(oldAttributes));
            } catch (OperationCanceledException ex) { callback.onLayoutCancelled(); }
              catch (Exception | LinkageError | OutOfMemoryError ex) {
                if(OfficeDocument.isWord(mime)||OfficeDocument.isExcel(mime)) { callback.onLayoutFailed("Office dosyası hazırlanamadı. Dosya hasarlı, korumalı veya çok büyük olabilir. PDF olarak kaydedip deneyin."); return; }
                callback.onLayoutFailed(isPdf() ? "PDF açılamadı. Dosya hasarlı veya parola korumalı olabilir." : "Dosya açılamadı veya boyutu çok büyük.");
              }
        });
    }

    @Override public void onWrite(PageRange[] requested, ParcelFileDescriptor destination,
                                  CancellationSignal cancel, WriteResultCallback callback) {
        worker.execute(() -> {
            try (ParcelFileDescriptor.AutoCloseOutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(destination)) {
                cancel.throwIfCanceled();
                ArrayList<Integer> pages = new ArrayList<>();
                for (int p=0; p<pageCount; p++) {
                    for (PageRange r : requested) {
                        if (p >= r.getStart() && p <= r.getEnd()) { pages.add(p); break; }
                    }
                }
                if (pages.isEmpty()) throw new IOException("Sayfa seçilmedi");
                if (isPdf() && pages.size()==pageCount) {
                    // Preserve text, graphics, and vector quality for whole-document printing.
                    try (InputStream input = new FileInputStream(pdfFile)) { copy(input,output,cancel); }
                } else if (isPdf()) {
                    writePdfSubset(pages, output, cancel);
                } else {
                    writeGenerated(pages,output,cancel);
                }
                output.flush();
                cancel.throwIfCanceled();
                callback.onWriteFinished(toRanges(pages));
            } catch(OperationCanceledException ex) { callback.onWriteCancelled(); }
              catch(Exception | OutOfMemoryError ex) { callback.onWriteFailed("Yazdırma dosyası hazırlanamadı."); }
        });
    }

    private void preparePdf(CancellationSignal cancel) throws IOException {
        if (pdfFile != null) return;
        File candidate = File.createTempFile("print_",".pdf",context.getCacheDir());
        boolean complete = false;
        try (InputStream input = openInput(); FileOutputStream output = new FileOutputStream(candidate)) {
            copy(input,output,cancel);
            complete = true;
        } finally {
            if (!complete) candidate.delete();
        }
        pdfFile = candidate;
    }

    private PdfRenderer openPdf() throws IOException {
        ParcelFileDescriptor descriptor=ParcelFileDescriptor.open(pdfFile,ParcelFileDescriptor.MODE_READ_ONLY);
        try { return new PdfRenderer(descriptor); }
        catch (IOException | RuntimeException e) { descriptor.close(); throw e; }
    }

    private InputStream openInput() throws IOException {
        InputStream in=context.getContentResolver().openInputStream(uri);
        if(in==null) throw new IOException("Dosya bulunamadı");
        return in;
    }
    private static void copy(InputStream input,java.io.OutputStream output,CancellationSignal cancel) throws IOException {
        byte[] buffer=new byte[65536];
        int n;
        while ((n=input.read(buffer))!=-1) { cancel.throwIfCanceled(); output.write(buffer,0,n); }
    }

    private void prepareImage(CancellationSignal cancel) throws IOException {
        if(image != null) return;
        cancel.throwIfCanceled();
        ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(),uri);
        image = ImageDecoder.decodeBitmap(source,(decoder,info,s) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            double scale = Math.min(1.0,Math.min(4500.0 / Math.max(w,h),Math.sqrt(10_000_000.0 / ((double)w*h))));
            decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        cancel.throwIfCanceled();
    }

    private void prepareOffice(CancellationSignal cancel) throws Exception {
        if(office!=null)return;
        File file=File.createTempFile("office_",".tmp",context.getCacheDir());
        try {
            try(InputStream in=openInput();FileOutputStream out=new FileOutputStream(file)){
                byte[] buffer=new byte[65536];long total=0;int n;
                while((n=in.read(buffer))!=-1){cancel.throwIfCanceled();total+=n;if(total>40_000_000)throw new IOException("Office dosyası çok büyük");out.write(buffer,0,n);}
            }
            office=OfficeDocument.read(file,mime,cancel::throwIfCanceled);
        } finally { file.delete(); }
    }

    private void prepareText(CancellationSignal cancel) throws IOException {
        if(text != null) return;
        StringBuilder sb=new StringBuilder();
        try(InputStreamReader reader=new InputStreamReader(openInput(),StandardCharsets.UTF_8)) {
            char[] ch=new char[8192];
            int n;
            while((n=reader.read(ch))!=-1) {
                cancel.throwIfCanceled();
                if(sb.length()+n>2_000_000) throw new IOException("Metin boyutu çok büyük");
                sb.append(ch,0,n);
            }
        }
        text=sb.toString();
        if(text.startsWith("\uFEFF")) text=text.substring(1);
    }
    private void layoutText(PrintAttributes attrs) {
        PrintedPdfDocument doc=new PrintedPdfDocument(context,attrs);
        try {
            Rect printable=doc.getPageContentRect();
            int margin=24;
            int width=Math.max(1,printable.width()-2*margin);
            int height=Math.max(1,printable.height()-2*margin);
            TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.BLACK); paint.setTextSize(11f);
            textLayout=StaticLayout.Builder.obtain(text,0,text.length(),paint,width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false).setLineSpacing(3,1).build();
            textPageLines.clear();
            int first=0, total=textLayout.getLineCount();
            while(first<total) {
                textPageLines.add(first);
                int last=first+1;
                while(last<total && textLayout.getLineBottom(last)-textLayout.getLineTop(first)<=height) last++;
                first=last;
            }
            if(textPageLines.isEmpty()) textPageLines.add(0);
            textPageLines.add(total);
        } finally { doc.close(); }
    }
    private void writePdfSubset(ArrayList<Integer> pages,java.io.OutputStream output,CancellationSignal cancel) throws IOException {
        PdfDocument doc=new PdfDocument();
        try (PdfRenderer renderer=openPdf()) {
            for(int index:pages) {
                cancel.throwIfCanceled();
                try(PdfRenderer.Page source=renderer.openPage(index)) {
                    int w=source.getWidth(), h=source.getHeight();
                    double scale=Math.min(200.0/72.0, Math.sqrt(12_000_000.0/((double)w*h)));
                    Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)Math.ceil(w*scale)),Math.max(1,(int)Math.ceil(h*scale)),Bitmap.Config.ARGB_8888);
                    try {
                        bitmap.eraseColor(Color.WHITE);
                        source.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        cancel.throwIfCanceled();
                        PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(w,h,index+1).create());
                        page.getCanvas().drawBitmap(bitmap,null,new RectF(0,0,w,h),new Paint(Paint.FILTER_BITMAP_FLAG));
                        doc.finishPage(page);
                    } finally { bitmap.recycle(); }
                }
            }
            cancel.throwIfCanceled();
            doc.writeTo(output);
        } finally { doc.close(); }
    }
    private void writeGenerated(ArrayList<Integer> pages,java.io.OutputStream output,CancellationSignal cancel) throws IOException {
        PrintedPdfDocument doc=new PrintedPdfDocument(context,attributes);
        try {
            for(int index:pages) {
                cancel.throwIfCanceled();
                PdfDocument.Page page=doc.startPage(index+1);
                Rect rect=page.getInfo().getContentRect();
                Canvas canvas=page.getCanvas();
                canvas.drawColor(Color.WHITE);
                if(isImage()) {
                    float scale=Math.min((float)rect.width()/image.getWidth(),(float)rect.height()/image.getHeight());
                    float w=image.getWidth()*scale,h=image.getHeight()*scale;
                    float x=rect.exactCenterX()-w/2,y=rect.exactCenterY()-h/2;
                    canvas.drawBitmap(image,null,new RectF(x,y,x+w,y+h),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
                } else if(OfficeDocument.isExcel(mime)) {
                    spreadsheet.drawPage(index,canvas,rect);
                } else {
                    int first=textPageLines.get(index), next=textPageLines.get(index+1);
                    int top=textLayout.getLineTop(first), bottom=textLayout.getLineTop(next);
                    canvas.save();
                    canvas.clipRect(rect.left+24,rect.top+24,rect.right-24,Math.min(rect.bottom-24,rect.top+24+bottom-top));
                    canvas.translate(rect.left+24,rect.top+24-top);
                    textLayout.draw(canvas);
                    canvas.restore();
                }
                doc.finishPage(page);
            }
            cancel.throwIfCanceled();
            doc.writeTo(output);
        } finally { doc.close(); }
    }

    private static PageRange[] toRanges(ArrayList<Integer> pages) {
        ArrayList<PageRange> result=new ArrayList<>();
        int first=pages.get(0),end=first;
        for(int i=1;i<pages.size();i++) {
            int p=pages.get(i);
            if(p==end+1) end=p;
            else { result.add(new PageRange(first,end)); first=end=p; }
        }
        result.add(new PageRange(first,end));
        return result.toArray(new PageRange[0]);
    }

    @Override public void onFinish() {
        worker.execute(() -> {
            if(pdfFile!=null) { pdfFile.delete(); pdfFile=null; }
            if(image!=null) { image.recycle(); image=null; }
            text=null; textLayout=null; office=null; spreadsheet=null;
        });
        worker.shutdown();
    }
}
