import com.sun.source.tree.*; import com.sun.source.util.*; import javax.tools.*; import java.io.*; import java.nio.file.*; import java.util.*;
/** Ogni concatenazione di stringhe diventa un modello con {0} {1}... */
public class Estrai {
  static Map<String,Set<String>> out=new LinkedHashMap<>();
  static void parti(ExpressionTree e, StringBuilder b, int[] n){
    while(e instanceof ParenthesizedTree p) e=p.getExpression();
    if(e instanceof BinaryTree x && x.getKind()==Tree.Kind.PLUS){ parti(x.getLeftOperand(),b,n); parti(x.getRightOperand(),b,n); return; }
    if(e instanceof LiteralTree l){ b.append(l.getValue()); return; }
    b.append("{"+(n[0]++)+"}");
  }
  static boolean stringa(ExpressionTree e){ while(e instanceof ParenthesizedTree p) e=p.getExpression(); if(e instanceof LiteralTree l) return l.getValue() instanceof String; if(e instanceof BinaryTree x&&x.getKind()==Tree.Kind.PLUS) return stringa(x.getLeftOperand())||stringa(x.getRightOperand()); return false; }
  public static void main(String[] a) throws Exception{
    JavaCompiler c=ToolProvider.getSystemJavaCompiler(); StandardJavaFileManager fm=c.getStandardFileManager(null,null,null);
    for(String d:a){ List<File> fs=new ArrayList<>(); try(var s=Files.walk(Path.of(d))){ s.filter(p->p.toString().endsWith(".java")&&!p.toString().contains("/stubs/")).forEach(p->fs.add(p.toFile())); }
      if(fs.isEmpty()) continue; JavacTask t=(JavacTask)c.getTask(null,fm,x->{},null,null,fm.getJavaFileObjectsFromFiles(fs));
      for(CompilationUnitTree u:t.parse()){ String nome=Path.of(d).getFileName()+"/"+Path.of(u.getSourceFile().getName()).getFileName();
        new TreeScanner<Void,Void>(){
          void metti(ExpressionTree e){ StringBuilder b=new StringBuilder(); parti(e,b,new int[1]); out.computeIfAbsent(b.toString(),k->new TreeSet<>()).add(nome); }
          public Void visitBinary(BinaryTree x,Void v){ if(x.getKind()==Tree.Kind.PLUS&&stringa(x)){ metti(x); giu(x); return null;} return super.visitBinary(x,v); }
          void giu(ExpressionTree e){ while(e instanceof ParenthesizedTree p) e=p.getExpression(); if(e instanceof BinaryTree y&&y.getKind()==Tree.Kind.PLUS){ giu(y.getLeftOperand()); giu(y.getRightOperand()); } else if(!(e instanceof LiteralTree)) scan(e,null); }
          public Void visitLiteral(LiteralTree l,Void v){ if(l.getValue() instanceof String) metti(l); return null; }
          public Void visitAnnotation(AnnotationTree q,Void v){return null;}
        }.scan(u,null); } }
    PrintWriter w=new PrintWriter(System.out,false,java.nio.charset.StandardCharsets.UTF_8);
    out.forEach((k,v)->w.println(String.join(",",v)+"\t"+k.replace("\\","\\\\").replace("\n","\\n").replace("\t","\\t"))); w.flush();
  }
}
