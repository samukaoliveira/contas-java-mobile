package br.com.contas.mobile.net;

import br.com.contas.mobile.util.Json;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import static org.junit.Assert.*;
import static br.com.contas.mobile.util.Json.*;

/** Run only against a disposable backend with CONTAS_TEST_URL and CONTAS_TEST_TOKEN. */
public class BackendIntegrationTest {
    private ApiClient api;
    private JSONObject post(String path,JSONObject body) throws Exception {
        Object value=api.request("POST",path,body);
        return value instanceof JSONArray ? ((JSONArray)value).getJSONObject(0) : (JSONObject)value;
    }
    private JSONObject put(String path,JSONObject body) throws Exception {
        Object value=api.request("PUT",path,body);
        return value instanceof JSONArray ? ((JSONArray)value).getJSONObject(0) : (JSONObject)value;
    }
    private JSONObject entry(String name,String date,String kind,Long account,Long card,Long category,
                             String repetition,Integer count,String amount) {
        return object("description",name,"date",date,"kind",kind,"amount",new BigDecimal(amount),
                "paid",false,"settledOn",null,"accountId",account,"cardId",card,"categoryId",category,
                "repetition",repetition,"count",count,"frequency","MENSAL","notes","Teste");
    }
    @Test public void exercisesFinancialWorkflows() throws Exception {
        String url=System.getenv("CONTAS_TEST_URL"), token=System.getenv("CONTAS_TEST_TOKEN");
        Assume.assumeTrue("Servidor de teste isolado não configurado",url!=null && token!=null);
        api=new ApiClient(ServerAddress.normalize(url,true),token,"");
        JSONObject me=api.getObject("/me");
        api=api.withSpace(me.getString("space"));
        String suffix=UUID.randomUUID().toString().substring(0,8), date=LocalDate.now().toString();
        String month=YearMonth.from(LocalDate.parse(date)).toString();
        JSONObject a=post("/accounts",object("name","Conta A "+suffix,"type","CHECKING",
                "initialBalance",new BigDecimal("1000.00"),"includeInTotal",true,"archived",false));
        JSONObject b=post("/accounts",object("name","Conta B "+suffix,"type","SAVINGS",
                "initialBalance",BigDecimal.ZERO,"includeInTotal",true,"archived",false));
        long aId=a.getLong("id"), bId=b.getLong("id");
        JSONObject category=post("/categories",object("name","Categoria "+suffix,"color","#087E83",
                "parentId",null,"archived",false));
        long categoryId=category.getLong("id");
        JSONObject card=post("/cards",object("description","Cartão "+suffix,"creditLimit",new BigDecimal("500"),
                "closingDay",10,"dueDay",20,"paymentAccountId",aId,"archived",false));
        long cardId=card.getLong("id");
        JSONObject e=post("/entries",entry("Despesa "+suffix,date,"DESPESA",aId,null,categoryId,"UNICO",null,"12.34"));
        long entryId=e.getLong("id");
        assertTrue(api.getObject("/entries?from="+date+"&to="+date+"&query="+suffix).getJSONArray("items").length()>0);
        JSONObject edit=object("description",e.getString("description"),"date",date,"kind","DESPESA","amount",new BigDecimal("12.34"),
                "paid",true,"settledOn",date,"accountId",aId,"categoryId",categoryId,"notes","Teste");
        put("/entries/"+entryId+"?scope=ATUAL",edit);
        edit.put("paid",false); edit.put("settledOn",JSONObject.NULL);
        put("/entries/"+entryId+"?scope=ATUAL",edit);
        assertNotNull(post("/entries/"+entryId+"/duplicate?date="+date,null).get("id"));
        byte[] receipt="comprovante de teste".getBytes(StandardCharsets.UTF_8);
        api.upload(entryId,"teste.txt","text/plain",receipt);
        long attachment=api.getArray("/entries/"+entryId+"/attachments").getJSONObject(0).getLong("id");
        ByteArrayOutputStream out=new ByteArrayOutputStream(); api.download("/attachments/"+attachment,out);
        assertArrayEquals(receipt,out.toByteArray());
        api.request("DELETE","/attachments/"+attachment,null);
        JSONObject transfer=post("/transfers",object("fromAccountId",aId,"toAccountId",bId,"description","Transferência "+suffix,
                "date",date,"amount",new BigDecimal("5.00"),"paid",true,"settledOn",date,"repetition","UNICO","frequency","MENSAL"));
        long transferEntry=transfer.getLong("id");
        api.request("PUT","/transfers/"+transferEntry+"/settlement",object("paid",false,"date",null));
        api.request("DELETE","/transfers/"+transferEntry+"?scope=ATUAL",null);
        JSONObject purchase=post("/entries",entry("Compra "+suffix,date,"DESPESA",null,cardId,categoryId,"PARCELADO",3,"120.00"));
        long invoice=purchase.getLong("invoiceId");
        JSONObject paid=post("/invoices/"+invoice+"/payments",object("date",date,"amount",new BigDecimal("20.00"),"accountId",aId));
        long payment=paid.getJSONArray("payments").getJSONObject(0).getLong("id");
        api.request("DELETE","/payments/"+payment,null);
        JSONObject carried=post("/invoices/"+invoice+"/carry",object("interest",new BigDecimal("1.00")));
        api.request("DELETE","/carries/"+carried.getLong("outgoingCarryId"),null);
        post("/entries/"+purchase.getLong("id")+"/move?offset=1",null);
        put("/budgets/"+month+"/"+categoryId,object("amount",new BigDecimal("200.00")));
        assertTrue(api.getObject("/budgets/"+month).getJSONArray("budgets").length()>0);
        assertNotNull(api.getObject("/dashboard?month="+month));
        assertNotNull(api.getArray("/reports/categories?from="+date+"&to="+date+"&grouping=DIA"));
        assertNotNull(api.getArray("/balances?from="+date+"&to="+date+"&grouping=DIA"));
        assertNotNull(api.getObject("/reports/period?from="+date+"&to="+date));
        assertTrue(api.getArray("/audit?page=0&size=20").length()>0);
        post("/accounts/"+bId+"/adjust",object("balance",new BigDecimal("50.00"),"date",date));
        JSONObject installments=post("/entries",entry("Série "+suffix,date,"DESPESA",aId,null,categoryId,"PARCELADO",3,"30.00"));
        String group=installments.getString("groupId");
        assertEquals(3,api.getObject("/entries?from="+date+"&to="+LocalDate.parse(date).plusMonths(3)+"&group="+group).getInt("total"));
        JSONObject seriesEdit=object("description","Série alterada "+suffix,"date",date,"kind","DESPESA",
                "amount",new BigDecimal("10.00"),"paid",false,"settledOn",null,"accountId",aId,
                "categoryId",categoryId,"notes","Teste");
        put("/entries/"+installments.getLong("id")+"?scope=FUTUROS",seriesEdit);
        api.request("DELETE","/entries/"+installments.getLong("id")+"?scope=TODOS",null);
        JSONObject external=post("/external-entries",object("reference","ext-"+suffix,"entry",
                entry("Externo "+suffix,date,"DESPESA",null,cardId,categoryId,"UNICO",null,"2.00")));
        put("/entries/"+external.getLong("id")+"/visibility",object("hidden",true));
        put("/entries/"+external.getLong("id")+"/visibility",object("hidden",false));
        api.request("POST","/budgets/copy?from="+month+"&to="+YearMonth.parse(month).plusMonths(1),null);
        JSONObject sub=post("/categories",object("name","Subcategoria "+suffix,"color","#087E83",
                "parentId",categoryId,"archived",false));
        put("/categories/"+sub.getLong("id"),object("name","Subcategoria "+suffix,"color","#087E83",
                "parentId",categoryId,"archived",true));
        api.request("DELETE","/categories/"+sub.getLong("id")+"?replacementId="+categoryId,null);
    }
}
