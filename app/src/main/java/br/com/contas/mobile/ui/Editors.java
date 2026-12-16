package br.com.contas.mobile.ui;

import android.app.AlertDialog;
import android.widget.*;
import br.com.contas.mobile.MainActivity;
import br.com.contas.mobile.net.ApiClient;
import br.com.contas.mobile.util.Amounts;
import br.com.contas.mobile.util.Json;
import org.json.JSONArray;
import org.json.JSONObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import static br.com.contas.mobile.util.Json.*;

public final class Editors {
    private final MainActivity a;
    private final Ui u;
    public Editors(MainActivity a) { this.a=a; u=a.ui; }
    private String today() { return LocalDate.now().toString(); }
    private String val(JSONObject j,String key,String fallback) {
        return j==null || j.isNull(key) ? fallback : j.optString(key,fallback);
    }
    private boolean flag(JSONObject j,String key,boolean fallback) {
        return j==null ? fallback : j.optBoolean(key,fallback);
    }
    private BigDecimal amount(JSONObject j,String key) { return j==null ? BigDecimal.ZERO : money(j,key); }
    private String optional(String value) { return value.isEmpty() ? null : value; }
    private List<Ui.Choice> choices(JSONArray rows,String field,String empty,Long exclude,boolean activeOnly) {
        List<Ui.Choice> result=new ArrayList<>();
        if (empty!=null) result.add(new Ui.Choice("",empty));
        for(int i=0;i<rows.length();i++) {
            JSONObject x=rows.optJSONObject(i);
            if (x==null || activeOnly && x.optBoolean("archived") || exclude!=null && exclude.equals(id(x,"id"))) continue;
            result.add(new Ui.Choice(x.optLong("id"),x.optString(field)));
        }
        return result;
    }
    private List<Ui.Choice> accounts(String empty) { return choices(a.accounts,"name",empty,null,true); }
    private List<Ui.Choice> cards(String empty) { return choices(a.cards,"description",empty,null,true); }
    private List<Ui.Choice> categories(String empty) { return choices(a.categories,"name",empty,null,true); }
    private List<Ui.Choice> scope() {
        return Arrays.asList(new Ui.Choice("ATUAL","Somente esta ocorrência"),
                new Ui.Choice("FUTUROS","Esta e as futuras"),new Ui.Choice("TODOS","Toda a série"));
    }
    private boolean series(JSONObject j) { return j!=null && !"UNICO".equals(j.optString("repetition","UNICO")); }
    private int number(String s,int min,int max) {
        try {
            int n=Integer.parseInt(s);
            if(n<min || n>max) throw new NumberFormatException();
            return n;
        } catch(NumberFormatException e) { throw new IllegalArgumentException("Informe um número de "+min+" a "+max+"."); }
    }
    private void recurrence(Ui.Form f) {
        f.choice("repetition","Repetição",Arrays.asList(new Ui.Choice("UNICO","Único"),
                new Ui.Choice("FIXO","Recorrente"),new Ui.Choice("PARCELADO","Parcelado")),"UNICO")
         .integer("count","Número de parcelas (2 a 360, apenas parcelado)","2")
         .choice("frequency","Frequência da recorrência",Arrays.asList(new Ui.Choice("MENSAL","Mensal"),
                new Ui.Choice("DIARIO","Diária"),new Ui.Choice("SEMANAL","Semanal"),new Ui.Choice("ANUAL","Anual")),"MENSAL");
    }
    private Integer count(Ui.Form f) {
        return "PARCELADO".equals(f.get("repetition")) ? number(f.get("count"),2,360) : null;
    }
    private String settled(Ui.Form f) { return f.checked("paid") ? f.required("settled") : null; }

    public void entry(JSONObject e) { entryForm(e,false); }
    public void entryExternal() { entryForm(null,true); }
    private void entryForm(JSONObject e,boolean external) {
        boolean edit=e!=null;
        String date=val(e,"date",today());
        Ui.Form f=u.form();
        if(external) f.text("reference","Referência externa (letras, números, ponto, _ e -)","");
        f.text("description","Descrição",val(e,"description",""))
         .date("date","Data",date)
         .amount("amount",edit?"Valor":"Valor total",edit?amount(e,"amount"):null)
         .choice("kind","Natureza",Arrays.asList(new Ui.Choice("DESPESA","Despesa"),
                 new Ui.Choice("RECEITA","Receita")),val(e,"kind","DESPESA"));
        if (!edit) {
            if(external) f.choice("card","Cartão",cards(null),"");
            else {
                f.choice("account","Conta (ou selecione um cartão abaixo)",accounts("Sem conta"),"")
                 .choice("card","Cartão",cards("Sem cartão"),"");
            }
        } else if(id(e,"cardId")==null) {
            f.choice("account","Conta",accounts("Sem conta"),id(e,"accountId"));
        }
        f.choice("category","Categoria",categories("Sem categoria"),id(e,"categoryId"))
         .text("notes","Observações",val(e,"notes",""))
         .check("paid","Liquidado (somente lançamentos sem cartão)",flag(e,"paid",false))
         .date("settled","Data da liquidação",val(e,"settledOn",date));
        if(!edit) recurrence(f);
        else if(series(e)) f.choice("scope","Aplicar a",scope(),"ATUAL");
        u.showForm(external?"Lançamento externo":edit?"Editar lançamento":"Novo lançamento",f,"Salvar",v -> {
            Long account=v.id("account"), card=v.id("card");
            if(card!=null && account!=null) throw new IllegalArgumentException("Selecione conta ou cartão.");
            if(external && (card==null || !v.required("reference").matches("[A-Za-z0-9._-]{1,140}")))
                throw new IllegalArgumentException("Informe um cartão e uma referência válida.");
            if(!edit && card!=null && v.checked("paid"))
                throw new IllegalArgumentException("Compras de cartão são liquidadas pela fatura.");
            if(edit && id(e,"cardId")!=null && v.checked("paid"))
                throw new IllegalArgumentException("Pague a fatura para liquidar a compra.");
            JSONObject data=object("description",v.required("description"),"date",v.required("date"),
                    "amount",v.positive("amount"),"kind",v.required("kind"),"paid",v.checked("paid"),
                    "settledOn",settled(v),"accountId",account,"categoryId",v.id("category"),"notes",optional(v.get("notes")));
            if(edit) {
                a.mutate("PUT","/entries/"+e.optLong("id")+"?scope="+(series(e)?v.get("scope"):"ATUAL"),data);
            } else {
                try {
                    data.put("cardId",card==null?JSONObject.NULL:card);
                    data.put("repetition",v.get("repetition"));
                    data.put("count",count(v)==null?JSONObject.NULL:count(v));
                    data.put("frequency",v.get("frequency"));
                } catch (org.json.JSONException ex) { throw new IllegalArgumentException(ex); }
                if(external) a.mutate("POST","/external-entries",object("reference",v.required("reference"),"entry",data));
                else a.mutate("POST","/entries",data);
            }
        });
    }
    public void transfer() {
        if(accounts(null).size()<2) { u.message("Transferência","Cadastre pelo menos duas contas ativas."); return; }
        Ui.Form f=u.form().choice("from","Conta de origem",accounts(null),"")
                .choice("to","Conta de destino",accounts(null),"")
                .text("description","Descrição","Transferência")
                .date("date","Data",today()).amount("amount","Valor total",null)
                .check("paid","Liquidada",true).date("settled","Data da liquidação",today());
        recurrence(f);
        u.showForm("Nova transferência",f,"Salvar",v -> {
            if(Objects.equals(v.id("from"),v.id("to"))) throw new IllegalArgumentException("Selecione contas diferentes.");
            a.mutate("POST","/transfers",object("fromAccountId",v.id("from"),"toAccountId",v.id("to"),
                    "description",v.required("description"),"date",v.required("date"),"amount",v.positive("amount"),
                    "paid",v.checked("paid"),"settledOn",settled(v),"repetition",v.get("repetition"),
                    "count",count(v),"frequency",v.get("frequency")));
        });
    }
    public void entryActions(JSONObject e) {
        if(e==null) return;
        long id=e.optLong("id");
        boolean transfer=!e.isNull("transferId"), card=!e.isNull("cardId");
        List<String> labels=new ArrayList<>(); List<Runnable> actions=new ArrayList<>();
        if(series(e) && !e.isNull("groupId")) add(labels,actions,"Consultar série",() -> a.pages.showSeries(e));
        if(!transfer) {
            add(labels,actions,"Editar",() -> entry(e));
            if(!card) add(labels,actions,e.optBoolean("paid")?"Reverter liquidação":"Liquidar",() -> settle(e,false));
            add(labels,actions,"Duplicar",() -> duplicate(id));
            add(labels,actions,"Comprovantes",() -> attachments(id));
            if(card) {
                add(labels,actions,"Mover para fatura anterior",() -> move(id,-1));
                add(labels,actions,"Mover para próxima fatura",() -> move(id,1));
                add(labels,actions,"Abrir fatura",() -> invoice(e.optLong("invoiceId")));
                if(!e.isNull("externalReference"))
                    add(labels,actions,e.optBoolean("hiddenFromInvoice")?"Mostrar na fatura":"Ocultar da fatura",
                            () -> a.mutate("PUT","/entries/"+id+"/visibility",object("hidden",!e.optBoolean("hiddenFromInvoice"))));
            }
        } else add(labels,actions,e.optBoolean("paid")?"Reverter liquidação":"Liquidar transferência",() -> settle(e,true));
        add(labels,actions,"Excluir",() -> deleteEntry(e,transfer));
        menu(e.optString("description"),labels,actions);
    }
    private void add(List<String> labels,List<Runnable> actions,String name,Runnable r) { labels.add(name); actions.add(r); }
    private void menu(String title,List<String> labels,List<Runnable> actions) {
        u.options(title,labels.toArray(new String[0]),i -> actions.get(i).run());
    }
    private void settle(JSONObject e,boolean transfer) {
        long id=e.optLong("id"); boolean paid=!e.optBoolean("paid");
        if(!paid) {
            u.confirm("Reverter liquidação","Deseja reverter a liquidação?",() -> settlement(e,transfer,false,null));
        } else {
            Ui.Form f=u.form().date("date","Data da liquidação",today());
            u.showForm("Liquidar",f,"Confirmar",v -> settlement(e,transfer,true,v.required("date")));
        }
    }
    private void settlement(JSONObject e,boolean transfer,boolean paid,String date) {
        long id=e.optLong("id");
        if(transfer) { a.mutate("PUT","/transfers/"+id+"/settlement",object("paid",paid,"date",date)); return; }
        JSONObject data=object("description",val(e,"description",""),"date",val(e,"date",today()),
                "amount",money(e,"amount"),"kind",val(e,"kind","DESPESA"),"paid",paid,"settledOn",date,
                "accountId",id(e,"accountId"),"categoryId",id(e,"categoryId"),"notes",val(e,"notes",null));
        a.mutate("PUT","/entries/"+id+"?scope=ATUAL",data);
    }
    private void duplicate(long id) {
        Ui.Form f=u.form().date("date","Data do novo lançamento",today());
        u.showForm("Duplicar lançamento",f,"Duplicar",v -> a.mutate("POST","/entries/"+id+"/duplicate?date="+v.required("date"),null));
    }
    private void move(long id,int offset) {
        u.confirm("Mover compra","Mover esta compra para a fatura "+(offset<0?"anterior":"seguinte")+"?",() ->
                a.mutate("POST","/entries/"+id+"/move?offset="+offset,null));
    }
    private void deleteEntry(JSONObject e,boolean transfer) {
        long id=e.optLong("id");
        Runnable current=() -> u.confirm("Excluir","Deseja excluir esta movimentação?",() ->
                a.mutate("DELETE",(transfer?"/transfers/":"/entries/")+id+"?scope=ATUAL",null));
        if(!series(e)) { current.run(); return; }
        List<Ui.Choice> scopes=scope(); String[] labels=new String[scopes.size()];
        for(int i=0;i<labels.length;i++) labels[i]=scopes.get(i).label;
        u.options("Escopo da exclusão",labels,i -> u.confirm("Excluir","Confirmar a exclusão selecionada?",() ->
                a.mutate("DELETE",(transfer?"/transfers/":"/entries/")+id+"?scope="+scopes.get(i).value,null)));
    }

    public void account(JSONObject x) {
        boolean edit=x!=null;
        Ui.Form f=u.form().text("name","Nome",val(x,"name",""))
                .choice("type","Tipo",Arrays.asList(new Ui.Choice("CHECKING","Conta corrente"),new Ui.Choice("SAVINGS","Poupança"),
                        new Ui.Choice("OTHER","Outra"),new Ui.Choice("CREDIT_CARD","Conta de cartão")),val(x,"type","CHECKING"))
                .amount("initial","Saldo inicial",amount(x,"initialBalance"))
                .check("total","Incluir no saldo geral",flag(x,"includeInTotal",true))
                .check("archived","Arquivada",flag(x,"archived",false));
        u.showForm(edit?"Editar conta":"Nova conta",f,"Salvar",v -> a.mutate(edit?"PUT":"POST",
                edit?"/accounts/"+x.optLong("id"):"/accounts",object("name",v.required("name"),"type",v.get("type"),
                        "initialBalance",v.amount("initial"),"includeInTotal",v.checked("total"),"archived",v.checked("archived"))));
    }
    public void accountActions(JSONObject x) {
        u.options(x.optString("name"),new String[]{"Editar conta","Ajustar saldo"},i -> {
            if(i==0) account(x); else {
                Ui.Form f=u.form().amount("balance","Saldo desejado",money(x,"balance")).date("date","Data do ajuste",today());
                u.showForm("Ajustar saldo",f,"Salvar",v -> a.mutate("POST","/accounts/"+x.optLong("id")+"/adjust",
                        object("balance",v.amount("balance"),"date",v.required("date"))));
            }
        });
    }
    public void card(JSONObject x) {
        boolean edit=x!=null;
        Ui.Form f=u.form().text("description","Nome do cartão",val(x,"description",""))
                .amount("limit","Limite",edit?money(x,"creditLimit"):null)
                .integer("closing","Dia de fechamento",val(x,"closingDay","1"))
                .integer("due","Dia de vencimento",val(x,"dueDay","10"))
                .choice("account","Conta padrão para pagamento",accounts("Sem conta padrão"),id(x,"paymentAccountId"))
                .check("archived","Arquivado",flag(x,"archived",false));
        u.showForm(edit?"Editar cartão":"Novo cartão",f,"Salvar",v -> {
            BigDecimal limit=v.amount("limit"); if(limit.signum()<0) throw new IllegalArgumentException("Limite inválido.");
            a.mutate(edit?"PUT":"POST",edit?"/cards/"+x.optLong("id"):"/cards",object("description",v.required("description"),
                    "creditLimit",limit,"closingDay",number(v.get("closing"),1,31),"dueDay",number(v.get("due"),1,31),
                    "paymentAccountId",v.id("account"),"archived",v.checked("archived")));
        });
    }
    public void cardActions(JSONObject x) {
        u.options(x.optString("description"),new String[]{"Editar cartão","Consultar faturas","Excluir cartão arquivado"},i -> {
            if(i==0) card(x); else if(i==1) a.pages.invoices(x.optLong("id")); else u.confirm("Excluir cartão","Cartões com faturas devem ser arquivados.",() ->
                    a.mutate("DELETE","/cards/"+x.optLong("id"),null));
        });
    }
    private List<Ui.Choice> roots(Long exclude,String empty) {
        List<Ui.Choice> out=new ArrayList<>(); if(empty!=null) out.add(new Ui.Choice("",empty));
        for(int i=0;i<a.categories.length();i++) {
            JSONObject x=a.categories.optJSONObject(i);
            if(x.isNull("parentId") && !x.optBoolean("archived") && !Objects.equals(id(x,"id"),exclude))
                out.add(new Ui.Choice(x.optLong("id"),x.optString("name")));
        }
        return out;
    }
    public void category(JSONObject x) {
        boolean edit=x!=null; Long id=id(x,"id");
        Ui.Form f=u.form().text("name","Nome",val(x,"name",""))
                .text("color","Cor hexadecimal",val(x,"color","#087E83"))
                .choice("parent","Categoria principal",roots(id,"Sem categoria principal"),id(x,"parentId"))
                .check("archived","Arquivada",flag(x,"archived",false));
        u.showForm(edit?"Editar categoria":"Nova categoria",f,"Salvar",v -> {
            String color=v.required("color");
            if(!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Use uma cor como #087E83.");
            a.mutate(edit?"PUT":"POST",edit?"/categories/"+id:"/categories",object("name",v.required("name"),
                    "color",color,"parentId",v.id("parent"),"archived",v.checked("archived")));
        });
    }
    public void categoryActions(JSONObject x) {
        u.options(x.optString("name"),new String[]{"Editar categoria","Excluir e substituir"},i -> {
            if(i==0) category(x); else {
                Ui.Form f=u.form().choice("replacement","Categoria principal substituta",roots(x.optLong("id"),null),"");
                u.showForm("Excluir categoria arquivada",f,"Substituir",v -> {
                    if(v.id("replacement")==null) throw new IllegalArgumentException("Cadastre uma categoria substituta.");
                    a.mutate("DELETE","/categories/"+x.optLong("id")+"?replacementId="+v.id("replacement"),null);
                });
            }
        });
    }

    public void invoice(long id) {
        ApiClient c=a.api;
        a.task(() -> c.getObject("/invoices/"+id), j -> {
            String name=label(a.cards,id(j,"cardId"),"description","Cartão");
            LinearLayout box=u.column(); u.pad(box,16);
            u.add(box,u.title(name+" · "+j.optString("month")));
            u.add(box,u.subtitle("Vencimento "+j.optString("dueDate")+" · "+j.optString("status")));
            u.gap(box,10);
            for(String[] field:new String[][]{{"expenses","Despesas"},{"credits","Créditos"},{"carry","Saldo recebido"},
                    {"total","Total"},{"paid","Pago"},{"outstanding","Em aberto"},{"transferredOut","Saldo transferido"}}) {
                u.add(box,u.subtitle(field[1]+" · "+Amounts.format(money(j,field[0]))));
            }
            u.gap(box,12);
            AlertDialog[] dialog=new AlertDialog[1];
            JSONArray entries=array(j,"entries"), payments=array(j,"payments");
            if(entries.length()>0) u.add(box,u.text("Compras e créditos",17,Ui.INK,true));
            for(int i=0;i<entries.length();i++) {
                JSONObject e=entries.optJSONObject(i);
                u.add(box,u.button(e.optString("description")+" · "+Amounts.format(money(e,"amount")),false,() -> {
                    dialog[0].dismiss(); entryActions(e);
                })); u.gap(box,5);
            }
            if(payments.length()>0) u.add(box,u.text("Pagamentos",17,Ui.INK,true));
            for(int i=0;i<payments.length();i++) {
                JSONObject p=payments.optJSONObject(i);
                u.add(box,u.button(p.optString("date")+" · "+Amounts.format(money(p,"amount")),false,() -> {
                    dialog[0].dismiss();
                    u.confirm("Estornar pagamento","Deseja estornar este pagamento?",() ->
                            a.mutate("DELETE","/payments/"+p.optLong("id"),null));
                })); u.gap(box,5);
            }
            u.gap(box,8);
            if(money(j,"outstanding").signum()>0) {
                u.add(box,u.button("Registrar pagamento",true,() -> { dialog[0].dismiss(); pay(j); })); u.gap(box,6);
                u.add(box,u.button("Transferir saldo para próxima fatura",false,() -> { dialog[0].dismiss(); carry(j); }));
            }
            if(!j.isNull("outgoingCarryId")) {
                u.add(box,u.button("Reverter transferência de saldo",false,() -> {
                    dialog[0].dismiss();
                    u.confirm("Reverter transferência","Deseja reverter o saldo transferido?",() ->
                            a.mutate("DELETE","/carries/"+j.optLong("outgoingCarryId"),null));
                }));
            }
            ScrollView scroll=new ScrollView(a); scroll.addView(box);
            dialog[0]=new AlertDialog.Builder(a).setTitle("Detalhes da fatura").setView(scroll)
                    .setNegativeButton("Fechar",null).create();
            dialog[0].show();
        });
    }
    private void pay(JSONObject j) {
        JSONObject card=find(a.cards,id(j,"cardId"));
        Long defaultAccount=card==null?null:id(card,"paymentAccountId");
        Ui.Form f=u.form().amount("amount","Valor do pagamento",money(j,"outstanding"))
                .date("date","Data do pagamento",today())
                .choice("account","Conta de pagamento",accounts("Sem conta"),defaultAccount);
        u.showForm("Pagar fatura",f,"Registrar",v -> a.mutate("POST","/invoices/"+j.optLong("id")+"/payments",
                object("amount",v.positive("amount"),"date",v.required("date"),"accountId",v.id("account"))));
    }
    private void carry(JSONObject j) {
        Ui.Form f=u.form().amount("interest","Juros em reais",BigDecimal.ZERO);
        u.showForm("Transferir saldo",f,"Transferir",v -> {
            BigDecimal interest=v.amount("interest");
            if(interest.signum()<0) throw new IllegalArgumentException("Os juros não podem ser negativos.");
            a.mutate("POST","/invoices/"+j.optLong("id")+"/carry",object("interest",interest));
        });
    }
    public void attachments(long id) {
        ApiClient c=a.api;
        a.task(() -> c.getArray("/entries/"+id+"/attachments"), rows -> {
            List<String> labels=new ArrayList<>(); List<Runnable> actions=new ArrayList<>();
            add(labels,actions,"Adicionar comprovante",() -> a.pickAttachment(id));
            for(int i=0;i<rows.length();i++) {
                JSONObject x=rows.optJSONObject(i);
                add(labels,actions,x.optString("filename"),() -> u.options(x.optString("filename"),
                        new String[]{"Salvar arquivo","Excluir"},n -> {
                    if(n==0) a.saveFile("/attachments/"+x.optLong("id"),x.optString("filename","arquivo"),
                            x.optString("mediaType","application/octet-stream"));
                    else u.confirm("Excluir comprovante","Deseja excluir o arquivo?",() -> {
                        a.mutate("DELETE","/attachments/"+x.optLong("id"),null);
                    });
                }));
            }
            menu("Comprovantes",labels,actions);
        });
    }
    public void bulk(List<Long> ids) {
        if(ids.isEmpty()) return;
        u.options("Ações em "+ids.size()+" lançamentos",new String[]{"Liquidar","Reverter liquidação","Alterar categoria","Excluir"},i -> {
            if(i==0) {
                Ui.Form f=u.form().date("date","Data da liquidação",today());
                u.showForm("Liquidar selecionados",f,"Liquidar",v -> a.mutate("POST","/entries/bulk",
                        object("ids",new JSONArray(ids),"paid",true,"settledOn",v.required("date"),"delete",false)));
            } else if(i==1) u.confirm("Reverter liquidação","Reverter os lançamentos selecionados?",() ->
                    a.mutate("POST","/entries/bulk",object("ids",new JSONArray(ids),"paid",false,"delete",false)));
            else if(i==2) {
                Ui.Form f=u.form().choice("category","Categoria",categories(null),"");
                u.showForm("Alterar categoria",f,"Salvar",v -> {
                    if(v.id("category")==null) throw new IllegalArgumentException("Cadastre uma categoria.");
                    a.mutate("POST","/entries/bulk",object("ids",new JSONArray(ids),"categoryId",v.id("category"),"delete",false));
                });
            } else u.confirm("Excluir selecionados","Excluir os lançamentos selecionados?",() ->
                    a.mutate("POST","/entries/bulk",object("ids",new JSONArray(ids),"delete",true)));
        });
    }
    public void budget(YearMonth month) {
        Ui.Form f=u.form().choice("category","Categoria",categories(null),"").amount("amount","Limite mensal",null);
        u.showForm("Definir limite · "+month,f,"Salvar",v -> {
            Long id=v.id("category"); if(id==null) throw new IllegalArgumentException("Cadastre uma categoria.");
            a.mutate("PUT","/budgets/"+month+"/"+id,object("amount",v.positive("amount")));
        });
    }
    public void budgetActions(YearMonth month,long id,JSONObject x) {
        u.options("Limite mensal",new String[]{"Editar limite","Excluir limite"},i -> {
            if(i==0) {
                Ui.Form f=u.form().amount("amount","Limite mensal",money(x,"limit"));
                u.showForm("Editar limite",f,"Salvar",v -> a.mutate("PUT","/budgets/"+month+"/"+id,object("amount",v.positive("amount"))));
            } else u.confirm("Excluir limite","Deseja excluir este limite?",() -> a.mutate("DELETE","/budgets/"+month+"/"+id,null));
        });
    }
    public void copyBudgets(YearMonth month) {
        Ui.Form f=u.form().text("from","Mês de origem (AAAA-MM)",month.minusMonths(1).toString())
                .text("to","Mês de destino (AAAA-MM)",month.toString());
        u.showForm("Copiar limites",f,"Copiar",v -> {
            YearMonth from=YearMonth.parse(v.required("from")), to=YearMonth.parse(v.required("to"));
            if(from.equals(to)) throw new IllegalArgumentException("Escolha meses diferentes.");
            u.confirm("Copiar limites","Copiar de "+from+" para "+to+"?",() ->
                    a.mutate("POST","/budgets/copy?from="+from+"&to="+to,null));
        });
    }
    public void clear() {
        Ui.Form f=u.form().text("confirmation","Digite EXCLUIR MOVIMENTAÇÕES","");
        u.showForm("Excluir todas as movimentações",f,"Continuar",v -> {
            if(!"EXCLUIR MOVIMENTAÇÕES".equals(v.get("confirmation"))) throw new IllegalArgumentException("Confirmação inválida.");
            u.confirm("Excluir movimentações","Esta operação remove movimentações do espaço atual. Continuar?",() ->
                    a.mutate("POST","/movements/clear",object("confirmation",v.get("confirmation"))));
        });
    }
}
