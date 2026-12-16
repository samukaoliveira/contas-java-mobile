package br.com.contas.mobile.ui;

import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import br.com.contas.mobile.MainActivity;
import br.com.contas.mobile.net.ApiClient;
import br.com.contas.mobile.util.Amounts;
import br.com.contas.mobile.util.Json;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.*;
import java.util.*;
import static br.com.contas.mobile.util.Json.*;

public final class Pages {
    public final MainActivity a;
    private final Ui u;
    public YearMonth month = YearMonth.now();
    private LocalDate from = month.atDay(1), to = month.atEndOfMonth();
    private String kind="", paid="", account="", card="", category="", query="", group="";
    private int page, auditPage;
    private boolean pendingBudget, reportInvoice;
    private final Set<Long> selected = new LinkedHashSet<>();
    private TextView bulkButton;
    private LocalDate reportFrom=month.atDay(1), reportTo=month.atEndOfMonth();
    private String grouping="MES", reportCategory="", reportAccount="", reportCard="", reportPaid="";
    public Pages(MainActivity a) { this.a=a; u=a.ui; }
    public void clearSelection() { selected.clear(); }
    private String cash(JSONObject o,String field) { return Amounts.format(money(o,field)); }
    private void heading(String title,String sub) {
        u.add(a.body,u.title(title)); if (!sub.isEmpty()) u.add(a.body,u.subtitle(sub)); u.gap(a.body,14);
    }
    private void action(String title,boolean primary,Runnable action) {
        u.add(a.body,u.button(title,primary,action)); u.gap(a.body,8);
    }
    private void empty(String text) { u.add(a.body,u.subtitle(text)); u.gap(a.body,12); }
    private void section(String title) { u.gap(a.body,10); u.add(a.body,u.text(title,19,Ui.INK,true)); u.gap(a.body,8); }
    private void monthPicker(Runnable change) {
        LinearLayout row=u.row();
        row.addView(u.button("‹",false,() -> { month=month.minusMonths(1); change.run(); }),new LinearLayout.LayoutParams(u.dp(48),-2));
        TextView m=u.text(month.getMonth().getDisplayName(java.time.format.TextStyle.FULL,new Locale("pt","BR"))+" / "+month.getYear(),16,Ui.INK,true);
        m.setGravity(Gravity.CENTER); row.addView(m,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(u.button("›",false,() -> { month=month.plusMonths(1); change.run(); }),new LinearLayout.LayoutParams(u.dp(48),-2));
        u.add(a.body,row); u.gap(a.body,12);
    }
    private void metric(LinearLayout box,String label,String value,int color) {
        LinearLayout line=u.row();
        line.addView(u.text(label,14,Ui.MUTED,false),new LinearLayout.LayoutParams(0,-2,1));
        line.addView(u.text(value,17,color,true)); u.add(box,line); u.gap(box,8);
    }
    public void home() {
        heading("Visão mensal","Resumo de caixa e faturas");
        monthPicker(a::reload);
        ApiClient c=a.api; YearMonth m=month;
        a.task(() -> c.getObject("/dashboard?month="+m), j -> {
            LinearLayout summary=u.card();
            metric(summary,"Receitas previstas",cash(j,"expectedIncome"),Ui.TEAL);
            metric(summary,"Despesas previstas",cash(j,"expectedExpenses"),Ui.RED);
            metric(summary,"Receitas realizadas",cash(j,"realizedIncome"),Ui.TEAL);
            metric(summary,"Despesas realizadas",cash(j,"realizedExpenses"),Ui.RED);
            metric(summary,"Saldo anterior",cash(j,"previousBalance"),Ui.INK);
            metric(summary,"Saldo projetado",cash(j,"projectedBalance"),Ui.INK);
            metric(summary,"Caixa liquidado",cash(j,"cashBalance"),Ui.INK);
            u.cardIn(a.body,summary);
            section("Faturas");
            JSONArray invoices=array(j,"invoices");
            if (invoices.length()==0) empty("Nenhuma fatura neste mês.");
            for (int i=0;i<invoices.length();i++) {
                JSONObject x=invoices.optJSONObject(i);
                String name=label(a.cards,id(x,"cardId"),"description","Cartão");
                invoiceCard(x,name);
            }
            section("Lançamentos"); action("Novo lançamento",true,() -> a.editors.entry(null));
            JSONArray es=array(j,"entries");
            if (es.length()==0) empty("Nenhum lançamento neste mês.");
            for (int i=0;i<es.length();i++) entryCard(es.optJSONObject(i),false);
        });
    }
    private void invoiceCard(JSONObject x,String name) {
        LinearLayout card=u.card();
        u.add(card,u.text(name,17,Ui.INK,true));
        u.add(card,u.subtitle("Vencimento "+x.optString("dueDate")+" · "+x.optString("status")));
        u.gap(card,6); metric(card,"Total",cash(x,"total"),Ui.INK);
        metric(card,"Em aberto",cash(x,"outstanding"),Ui.RED);
        u.clickable(card,() -> a.editors.invoice(x.optLong("id"))); u.cardIn(a.body,card);
    }
    private String entryName(JSONObject e) {
        String rep=e.optString("repetition");
        return e.optString("description")+("PARCELADO".equals(rep) ? " ("+e.optInt("sequence")+"/"+e.optInt("count")+")" : "");
    }
    private void entryCard(JSONObject e,boolean selectable) {
        LinearLayout card=u.card(), row=u.row();
        boolean income="RECEITA".equals(e.optString("kind"));
        LinearLayout names=u.column();
        u.add(names,u.text(entryName(e),16,Ui.INK,true));
        Long acct=id(e,"accountId"), cat=id(e,"categoryId"), cd=id(e,"cardId");
        String location=cd!=null?label(a.cards,cd,"description","Cartão"):label(a.accounts,acct,"name","Sem conta");
        String catName=label(a.categories,cat,"name","Sem categoria");
        String status=cd!=null?"Fatura":e.optBoolean("paid")?"Liquidado":"Pendente";
        u.add(names,u.subtitle(e.optString("date")+" · "+location));
        u.add(names,u.subtitle(catName+" · "+status+(e.optBoolean("hiddenFromInvoice")?" · Oculto":"")));
        row.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(u.text((income?"+ ":"− ")+cash(e,"amount"),15,income?Ui.TEAL:Ui.RED,true));
        u.add(card,row);
        if (selectable && e.isNull("transferId")) {
            CheckBox b=new CheckBox(a); b.setText(br.com.contas.mobile.R.string.select_entry); b.setChecked(selected.contains(e.optLong("id")));
            b.setOnCheckedChangeListener((v,checked) -> { if (checked) selected.add(e.optLong("id")); else selected.remove(e.optLong("id"));
                updateBulkButton();
            });
            u.add(card,b);
        }
        u.clickable(card,() -> a.editors.entryActions(e)); u.cardIn(a.body,card);
    }
    public void entries() {
        heading("Movimentos","Consulta por data de lançamento");
        action("Novo lançamento",true,() -> a.editors.entry(null));
        action("Nova transferência",false,() -> a.editors.transfer());
        action("Filtrar · "+from+" a "+to,false,this::filter);
        if (!group.isEmpty()) action("Remover filtro de série",false,() -> { group=""; page=0; selected.clear(); a.reload(); });
        bulkButton=u.button("",false,() -> a.editors.bulk(new ArrayList<>(selected)));
        u.add(a.body,bulkButton); updateBulkButton(); u.gap(a.body,8);
        StringBuilder path=new StringBuilder("/entries?from="+from+"&to="+to+"&page="+page+"&size=30");
        param(path,"kind",kind); param(path,"paid",paid); param(path,"accountId",account);
        param(path,"cardId",card); param(path,"categoryId",category); param(path,"query",query); param(path,"group",group);
        ApiClient c=a.api; String url=path.toString();
        a.task(() -> c.getObject(url), result -> {
            JSONArray es=array(result,"items");
            if (es.length()==0) empty("Nenhum resultado.");
            for (int i=0;i<es.length();i++) entryCard(es.optJSONObject(i),true);
            LinearLayout nav=u.row();
            nav.addView(u.button("Anterior",false,() -> { if(page>0) {page--; selected.clear(); a.reload();} }),new LinearLayout.LayoutParams(0,-2,1));
            nav.addView(u.text("  "+(page+1)+"  ",14,Ui.MUTED,true));
            nav.addView(u.button("Próxima",false,() -> { if((page+1)*30<result.optInt("total")) {page++; selected.clear(); a.reload();} }),new LinearLayout.LayoutParams(0,-2,1));
            u.add(a.body,nav); u.gap(a.body,8);
        });
    }
    private void updateBulkButton() {
        if(bulkButton==null) return;
        int count=selected.size();
        bulkButton.setText(a.getResources().getQuantityString(br.com.contas.mobile.R.plurals.bulk_actions,count,count));
        bulkButton.setVisibility(selected.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
    }
    private static void param(StringBuilder b,String name,String value) {
        if (value!=null && !value.isEmpty()) b.append("&").append(name).append("=").append(ApiClient.encode(value));
    }
    public void showSeries(JSONObject entry) {
        String groupId=entry.optString("groupId","");
        if(groupId.isEmpty()) return;
        LocalDate start=LocalDate.parse(entry.optString("date"));
        group=groupId; from=start; to=start.plusYears(1); kind=""; paid=""; account="";
        card=""; category=""; query=""; page=0; selected.clear(); a.go("entries");
    }
    public List<Ui.Choice> options(JSONArray list,String field,String empty) {
        List<Ui.Choice> out=new ArrayList<>(); if (empty!=null) out.add(new Ui.Choice("",empty));
        for (int i=0;i<list.length();i++) {
            JSONObject x=list.optJSONObject(i);
            out.add(new Ui.Choice(x.optLong("id"),x.optString(field)));
        }
        return out;
    }
    private void filter() {
        Ui.Form f=u.form().date("from","De",from.toString()).date("to","Até",to.toString())
                .text("query","Descrição",query)
                .choice("kind","Natureza",Arrays.asList(new Ui.Choice("","Todas"),new Ui.Choice("RECEITA","Receita"),new Ui.Choice("DESPESA","Despesa")),kind)
                .choice("paid","Situação",Arrays.asList(new Ui.Choice("","Todas"),new Ui.Choice("true","Liquidado"),new Ui.Choice("false","Pendente")),paid)
                .choice("account","Conta",options(a.accounts,"name","Todas"),account)
                .choice("card","Cartão",options(a.cards,"description","Todos"),card)
                .choice("category","Categoria",options(a.categories,"name","Todas"),category);
        u.showForm("Filtrar movimentos",f,"Aplicar",v -> {
            LocalDate f1=LocalDate.parse(v.required("from")), t=LocalDate.parse(v.required("to"));
            if (f1.isAfter(t)) throw new IllegalArgumentException("Período inválido.");
            from=f1; to=t; kind=v.get("kind"); paid=v.get("paid"); account=v.get("account");
            card=v.get("card"); category=v.get("category"); query=v.get("query"); page=0; selected.clear(); a.reload();
        });
    }
    private void catalogCard(String title,String detail,Runnable action) {
        LinearLayout card=u.card(); u.add(card,u.text(title,17,Ui.INK,true)); u.add(card,u.subtitle(detail));
        u.clickable(card,action); u.cardIn(a.body,card);
    }
    public void catalog() {
        heading("Cadastros","Contas, cartões e categorias");
        section("Contas"); action("Nova conta",true,() -> a.editors.account(null));
        for (int i=0;i<a.accounts.length();i++) {
            JSONObject x=a.accounts.optJSONObject(i);
            catalogCard(x.optString("name")+(x.optBoolean("archived")?" · Arquivada":""),
                    x.optString("type")+" · "+cash(x,"balance"),() -> a.editors.accountActions(x));
        }
        section("Cartões"); action("Novo cartão",true,() -> a.editors.card(null));
        for (int i=0;i<a.cards.length();i++) {
            JSONObject x=a.cards.optJSONObject(i);
            catalogCard(x.optString("description")+(x.optBoolean("archived")?" · Arquivado":""),
                    "Disponível "+cash(x,"availableLimit")+" · Limite "+cash(x,"creditLimit"),() -> a.editors.cardActions(x));
        }
        section("Categorias"); action("Nova categoria",true,() -> a.editors.category(null));
        for (int i=0;i<a.categories.length();i++) {
            JSONObject x=a.categories.optJSONObject(i);
            String parent=label(a.categories,id(x,"parentId"),"name","");
            catalogCard((parent.isEmpty()?"":parent+" / ")+x.optString("name")+(x.optBoolean("archived")?" · Arquivada":""),
                    x.optString("color"),() -> a.editors.categoryActions(x));
        }
    }
    public void reports() {
        heading("Relatórios","Competência, caixa e evolução dos saldos");
        action("Configurar relatório",true,this::reportFilter);
        action("Faturas por período",false,() -> invoices(null));
        u.add(a.body,u.subtitle(reportFrom+" a "+reportTo+" · "+grouping)); u.gap(a.body,12);
        String base="from="+reportFrom+"&to="+reportTo+"&grouping="+grouping;
        StringBuilder filter=new StringBuilder(base);
        param(filter,"categoryId",reportCategory); param(filter,"accountId",reportAccount);
        param(filter,"cardId",reportCard); param(filter,"paid",reportPaid);
        filter.append("&invoiceDate=").append(reportInvoice);
        StringBuilder balances=new StringBuilder(base); param(balances,"accountId",reportAccount);
        StringBuilder period=new StringBuilder("/reports/period?from="+reportFrom+"&to="+reportTo); param(period,"accountId",reportAccount);
        ApiClient c=a.api;
        a.task(() -> new Object[]{c.getArray("/reports/categories?"+filter),c.getArray("/balances?"+balances),c.getObject(period.toString())}, r -> {
            JSONArray rows=(JSONArray)r[0], points=(JSONArray)r[1]; JSONObject totals=(JSONObject)r[2];
            LinearLayout summary=u.card();
            metric(summary,"Receitas previstas",cash(totals,"expectedIncome"),Ui.TEAL);
            metric(summary,"Despesas previstas",cash(totals,"expectedExpenses"),Ui.RED);
            metric(summary,"Receitas realizadas",cash(totals,"realizedIncome"),Ui.TEAL);
            metric(summary,"Despesas realizadas",cash(totals,"realizedExpenses"),Ui.RED);
            metric(summary,"Saldo projetado",cash(totals,"projectedBalance"),Ui.INK); u.cardIn(a.body,summary);
            section("Categorias");
            if(rows.length()==0) empty("Sem resultados.");
            double max=1;
            for(int i=0;i<rows.length();i++) max=Math.max(max,money(rows.optJSONObject(i),"expenses").doubleValue());
            for(int i=0;i<rows.length();i++) {
                JSONObject x=rows.optJSONObject(i); LinearLayout card=u.card();
                u.add(card,u.text(x.optString("period")+" · "+x.optString("category"),15,Ui.INK,true));
                u.add(card,u.subtitle("Receitas "+cash(x,"income")+" · Despesas "+cash(x,"expenses")));
                int color=Ui.TEAL; try {color=Color.parseColor(x.optString("color"));} catch(Exception ignored) {}
                int width=Math.max(1,(int)(220*money(x,"expenses").doubleValue()/max));
                LinearLayout bar=u.row(); bar.setBackground(u.shape(Ui.LINE,4,0));
                android.view.View fill=new android.view.View(a); fill.setBackgroundColor(color); bar.addView(fill,new LinearLayout.LayoutParams(u.dp(width),u.dp(8)));
                bar.setClipToOutline(true); u.gap(card,6); u.add(card,bar); u.cardIn(a.body,card);
            }
            section("Evolução do saldo");
            if(points.length()>0) {
                a.body.addView(new BalanceChart(a,points),new LinearLayout.LayoutParams(-1,u.dp(180)));
                u.gap(a.body,10);
            }
            for(int i=0;i<points.length();i++) {
                JSONObject x=points.optJSONObject(i); catalogCard(x.optString("period"),cash(x,"balance"),() -> {});
            }
        });
    }
    private void reportFilter() {
        Ui.Form f=u.form().date("from","De",reportFrom.toString()).date("to","Até",reportTo.toString())
                .choice("group","Agrupar",Arrays.asList(new Ui.Choice("DIA","Dia"),new Ui.Choice("SEMANA","Semana"),new Ui.Choice("MES","Mês"),new Ui.Choice("ANO","Ano")),grouping)
                .choice("category","Categoria",options(a.categories,"name","Todas"),reportCategory)
                .choice("account","Conta",options(a.accounts,"name","Todas"),reportAccount)
                .choice("card","Cartão",options(a.cards,"description","Todos"),reportCard)
                .choice("paid","Situação",Arrays.asList(new Ui.Choice("","Todas"),new Ui.Choice("true","Liquidado"),new Ui.Choice("false","Pendente")),reportPaid)
                .check("invoice","Usar data da fatura no relatório de categorias",reportInvoice);
        u.showForm("Filtros do relatório",f,"Gerar",v -> {
            LocalDate x=LocalDate.parse(v.required("from")), y=LocalDate.parse(v.required("to"));
            if(x.isAfter(y))throw new IllegalArgumentException("Período inválido.");
            reportFrom=x; reportTo=y; grouping=v.get("group"); reportCategory=v.get("category"); reportAccount=v.get("account");
            reportCard=v.get("card"); reportPaid=v.get("paid"); reportInvoice=v.checked("invoice"); a.reload();
        });
    }
    public void invoices(Long cardId) {
        Ui.Form f=u.form().text("from","Mês inicial (AAAA-MM)",month.getYear()+"-01")
                .text("to","Mês final (AAAA-MM)",month.getYear()+"-12")
                .choice("card","Cartão",options(a.cards,"description","Todos"),cardId);
        u.showForm("Consultar faturas",f,"Consultar",v -> {
            YearMonth x=YearMonth.parse(v.required("from")), y=YearMonth.parse(v.required("to"));
            if(x.isAfter(y))throw new IllegalArgumentException("Período inválido.");
            String path="/invoices?from="+x+"&to="+y+(v.get("card").isEmpty()?"":"&cardId="+v.get("card"));
            ApiClient c=a.api;
            a.task(() -> c.getArray(path), arr -> {
                android.app.AlertDialog.Builder d=new android.app.AlertDialog.Builder(a).setTitle("Faturas");
                String[] labels=new String[arr.length()];
                for(int i=0;i<arr.length();i++) {
                    JSONObject j=arr.optJSONObject(i);
                    labels[i]=label(a.cards,id(j,"cardId"),"description","Cartão")+" · "+j.optString("month")+" · "+cash(j,"outstanding");
                }
                d.setItems(labels,(dlg,n) -> a.editors.invoice(arr.optJSONObject(n).optLong("id"))).setNegativeButton("Fechar",null).show();
            });
        });
    }
    public void more() {
        heading("Mais recursos","Acesso às demais operações");
        action("Limites de gastos",true,() -> a.go("budgets"));
        action("Histórico de alterações",false,() -> { auditPage=0; a.go("audit"); });
        action("Transferências",false,() -> a.editors.transfer());
        action("Lançamento externo de cartão",false,() -> a.editors.entryExternal());
        action("Excluir movimentações",false,() -> a.editors.clear());
    }
    public void budgets() {
        heading("Limites de gastos","Valores por categoria e mês"); monthPicker(a::reload);
        action("Definir limite",true,() -> a.editors.budget(month));
        action("Copiar mês anterior",false,() -> a.editors.copyBudgets(month));
        CheckBox check=new CheckBox(a); check.setText(br.com.contas.mobile.R.string.include_pending); check.setChecked(pendingBudget);
        check.setOnCheckedChangeListener((b,v) -> { pendingBudget=v; a.reload(); }); u.add(a.body,check);
        ApiClient c=a.api; YearMonth m=month;
        a.task(() -> c.getObject("/budgets/"+m), j -> {
            section("Limites principais · "+cash(j,"rootLimits"));
            JSONArray list=array(j,"budgets");
            if(list.length()==0) empty("Nenhum limite definido.");
            for(int i=0;i<list.length();i++) {
                JSONObject x=list.optJSONObject(i); long id=x.optLong("categoryId");
                java.math.BigDecimal used=money(x,"paid").add(pendingBudget?money(x,"pending"):java.math.BigDecimal.ZERO);
                String title=label(a.categories,id,"name","Categoria");
                catalogCard(title,Amounts.format(used)+" de "+cash(x,"limit"),() -> a.editors.budgetActions(m,id,x));
            }
        });
    }
    public void audit() {
        heading("Histórico","Alterações registradas no espaço");
        ApiClient c=a.api; int p=auditPage;
        a.task(() -> c.getArray("/audit?page="+p+"&size=50"), rows -> {
            if(rows.length()==0) empty("Nenhum registro.");
            for(int i=0;i<rows.length();i++) {
                JSONObject x=rows.optJSONObject(i); LinearLayout card=u.card();
                u.add(card,u.text(x.optString("action"),16,Ui.INK,true));
                u.add(card,u.subtitle(x.optString("time")+" · "+x.optString("actor")));
                u.add(card,u.text(x.optString("detail"),14,Ui.MUTED,false));
                u.clickable(card,() -> u.message("Detalhes",x.optString("detail")+"\nAntes\n"+
                        (x.isNull("beforeState")?"—":x.optString("beforeState"))+"\nDepois\n"+
                        (x.isNull("afterState")?"—":x.optString("afterState")))); u.cardIn(a.body,card);
            }
            if(p>0) action("Página anterior",false,() -> { auditPage--; a.reload(); });
            if(rows.length()==50) action("Próxima página",false,() -> { auditPage++; a.reload(); });
        });
    }
}
