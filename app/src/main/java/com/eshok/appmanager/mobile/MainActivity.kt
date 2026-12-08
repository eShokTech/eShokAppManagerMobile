package com.eshok.appmanager.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal val Purple = Color(0xFF6C4AB6)
internal val Lilac = Color(0xFFCBB9E8)
internal val Muted = Color(0xFF77717F)
internal val Soft = Color(0xFFFBFAFC)

class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val store = SecureStore(this)
  setContent { MaterialTheme(colorScheme=lightColorScheme(primary=Purple,secondary=Lilac,background=Soft,surface=Color.White)) { AppRoot(store) } }
 }
}

@Composable
private fun AppRoot(store: SecureStore) {
 var url by remember { mutableStateOf(store.getText("server_url")) }
 var user by remember { mutableStateOf(store.getText("username","admin")) }
 var token by remember { mutableStateOf(store.getSecret("access_token")) }
 var tab by remember { mutableStateOf("Resumen") }
 var dashboard by remember { mutableStateOf<JSONObject?>(null) }
 var licenses by remember { mutableStateOf(JSONArray()) }
 var products by remember { mutableStateOf(JSONArray()) }
 var profiles by remember { mutableStateOf(JSONArray()) }
 var events by remember { mutableStateOf(JSONArray()) }
 var registrations by remember { mutableStateOf(JSONArray()) }
 var selected by remember { mutableStateOf<JSONObject?>(null) }
 var showIssueForm by remember { mutableStateOf(false) }
 var issuedLicenseKey by remember { mutableStateOf("") }
 var issueError by remember { mutableStateOf("") }
 var busy by remember { mutableStateOf(false) }
 var connected by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf("") }
 var notice by remember { mutableStateOf("") }
 var reload by remember { mutableIntStateOf(0) }
 val scope = rememberCoroutineScope()
 val clipboard = LocalClipboardManager.current

 suspend fun refreshData() {
  val t=token ?: return
  busy=true; error=""
  try {
   when(tab) {
    "Resumen" -> dashboard=RemoteApi.call(url,"admin/dashboard",token=t) as JSONObject
    "Licencias" -> {
     licenses=RemoteApi.call(url,"licenses?limit=500",token=t) as JSONArray
     products=RemoteApi.call(url,"products",token=t) as JSONArray
     profiles=RemoteApi.call(url,"license-profiles?product_code=eshokfix&include_disabled=false",token=t) as? JSONArray ?: JSONArray()
    }
    "Ajustes" -> dashboard=RemoteApi.call(url,"server/status",token=t) as JSONObject
   }
   connected=true
  } catch(e:Exception) {
   connected=false
   if(e is RemoteApiException && e.status==401) { store.clearSession(); token=null; selected=null; error="La sesión expiró. Inicia sesión nuevamente." }
   else error=e.message ?: "No se pudo conectar con App Manager."
  }
  finally { busy=false }
 }
 fun createLicense(payload: JSONObject) {
  scope.launch {
   busy=true; issueError=""; error=""; notice=""
   try {
    val created=RemoteApi.call(url,"licenses","POST",token,payload) as? JSONObject
     ?: throw IllegalStateException("App Manager devolvió una respuesta de emisión no válida.")
    val key=created.optString("license_key",created.optString("license_serial")).trim()
    licenses=RemoteApi.call(url,"licenses?limit=500",token=token) as JSONArray
    if(key.isNotBlank()) {
     issuedLicenseKey=key
     notice="Licencia emitida correctamente."
    } else {
     issueError="La licencia se emitió, pero el servidor no devolvió la clave comercial. Consulta la licencia en el listado y usa Consultar número de serie."
    }
   } catch(e:Exception) {
    if(e is RemoteApiException && e.status==401) {
     store.clearSession(); token=null; selected=null
     issueError="La sesión expiró. Inicia sesión nuevamente."
    } else issueError=e.message ?: "No se pudo emitir la licencia."
   } finally { busy=false }
  }
 }
 fun act(message:String, operation:suspend ()->Any?) {
  scope.launch {
   busy=true; error=""; notice=""
   try {
    val result=operation()
    if(result is JSONObject && (result.has("license_key") || result.has("license_serial"))) {
     notice="$message Clave: ${result.optString("license_key",result.optString("license_serial"))}"
    } else notice=message
    if(message.startsWith("Licencia bloqueada eliminada")) selected=null
    else {
     val current=selected
     if(current!=null) selected=RemoteApi.call(url,"licenses/${current.optString("license_id",current.optString("id"))}",token=token) as? JSONObject
    }
    refreshData()
   } catch(e:Exception) {
    if(e is RemoteApiException && e.status==401) { store.clearSession(); token=null; selected=null; error="La sesión expiró. Inicia sesión nuevamente." }
    else error=e.message ?: "La operación falló."
   }
   finally { busy=false }
  }
 }
 LaunchedEffect(token,tab,reload) { if(token!=null) refreshData() }

 if(token==null) {
  LoginView(url,user,busy,error,{url=it;store.putText("server_url",it)},{user=it;store.putText("username",it)}) { u,n,p ->
   scope.launch {
    busy=true;error=""
    try {
     val session=RemoteApi.login(u,n,p)
     token=session.getString("access_token");store.putSecret("access_token",token!!)
     store.putText("expires_at",session.optString("expires_at"));store.putText("server_url",u);store.putText("username",n)
     url=u;user=n
    } catch(e:Exception) { error=e.message ?: "Credenciales o conexión incorrectas." }
    finally { busy=false }
   }
  }
  return
 }
 Scaffold(
  topBar={ Column(Modifier.background(Color.White)) {
   Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
    Image(painter=painterResource(R.drawable.eshok_tech_logo),contentDescription="eShok Tech",modifier=Modifier.width(92.dp).height(46.dp),contentScale=ContentScale.Fit)
    Spacer(Modifier.width(11.dp))
    Column(Modifier.weight(1f)) { Text("eShok App Manager",fontWeight=FontWeight.Bold,fontSize=17.sp);Text("Control remoto · $user",color=Muted,fontSize=11.sp) }
    Surface(color=if(connected) Color(0xFFE9F6EF) else Color(0xFFFFF1E5),shape=RoundedCornerShape(30.dp)) { Text(if(connected) "EN LÍNEA" else "SIN CONEXIÓN",Modifier.padding(horizontal=8.dp,vertical=5.dp),fontSize=9.sp,fontWeight=FontWeight.Bold,color=if(connected) Color(0xFF176B43) else Color(0xFF9A5A12)) }
    IconButton(onClick={reload++}) { Icon(Icons.Default.Refresh,"Actualizar",tint=Purple) }
   }
   HorizontalDivider(color=Color(0xFFEFEAF4))
  } },
  bottomBar={ if(!(tab=="Licencias" && showIssueForm)) NavigationBar(containerColor=Color.White) {
   listOf("Resumen","Licencias","Ajustes").forEach { name ->
    val icon=when(name) { "Resumen"->Icons.Default.Dashboard;"Licencias"->Icons.Default.Key;else->Icons.Default.Settings }
    NavigationBarItem(selected=tab==name,onClick={tab=name;selected=null;showIssueForm=false;issuedLicenseKey="";issueError="";error="";notice=""},icon={Icon(icon,null)},label={Text(name,fontSize=9.sp)})
   }
  } },containerColor=Soft
 ) { pad ->
  Column(Modifier.fillMaxSize().padding(pad)) {
   if(error.isNotBlank()) NoticeBar(error,true){error=""}
   if(notice.isNotBlank()) NoticeBar(notice,false){notice=""}
   if(busy) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Purple)
   when {
    selected!=null -> LicenseDetail(selected!!,{selected=null},{id->
     act("Detalle actualizado.") { RemoteApi.call(url,"licenses/$id",token=token) }
    },{msg,path,method,body->act(msg){RemoteApi.call(url,path,method,token,body)}})
    tab=="Resumen" -> DashboardView(dashboard){tab="Licencias"}
    tab=="Licencias" && showIssueForm -> LicenseIssuanceScreen(
     products=products,
     profiles=profiles,
     submitting=busy,
     externalError=issueError,
     issuedKey=issuedLicenseKey,
     onBack={showIssueForm=false;issuedLicenseKey="";issueError=""},
     onCopy={clipboard.setText(AnnotatedString(it));notice="Clave copiada al portapapeles."},
     onSubmit={payload->issueError="";createLicense(payload)}
    )
    tab=="Licencias" -> LicensesView(licenses,products,profiles,{item->
     scope.launch { try {busy=true;selected=RemoteApi.call(url,"licenses/${item.optString("license_id",item.optString("id"))}",token=token) as JSONObject}
      catch(e:Exception){error=e.message ?: "No se pudo abrir la licencia."} finally{busy=false} }
    },{showIssueForm=true;issuedLicenseKey="";issueError="";notice=""})
    else -> SettingsView(url,dashboard,{scope.launch {
     runCatching {RemoteApi.call(url,"auth/session","DELETE",token)}
     store.clearSession();token=null;selected=null
    }},{old,next->act("PIN actualizado. Vuelve a iniciar sesión.") {
     val result=RemoteApi.call(url,"auth/change-pin","POST",token,JSONObject().put("current_pin",old).put("new_pin",next))
     store.clearSession();token=null;result
    }})
   }
  }
 }
}

@Composable
private fun LoginView(url0:String,user0:String,busy:Boolean,error:String,onUrl:(String)->Unit,onUser:(String)->Unit,onLogin:(String,String,String)->Unit) {
 var url by remember { mutableStateOf(url0) };var user by remember { mutableStateOf(user0.ifBlank{"admin"}) };var pin by remember { mutableStateOf("") }
 Box(Modifier.fillMaxSize().background(Soft),contentAlignment=Alignment.Center) {
  Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
   Image(painter=painterResource(R.drawable.eshok_tech_logo),contentDescription="eShok Tech",modifier=Modifier.width(238.dp).height(120.dp),contentScale=ContentScale.Fit)
   Spacer(Modifier.height(7.dp));Text("APP MANAGER",fontSize=12.sp,fontWeight=FontWeight.Bold,color=Purple,letterSpacing=2.sp)
   Text("Administración segura desde cualquier lugar",fontSize=12.sp,color=Muted)
   Spacer(Modifier.height(22.dp))
   Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=Color.White)) {
    Column(Modifier.padding(19.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
     Text("Conectar con el servidor",fontWeight=FontWeight.Bold,fontSize=18.sp)
     OutlinedTextField(url,{url=it;onUrl(it)},Modifier.fillMaxWidth(),label={Text("URL HTTPS de App Manager")},placeholder={Text("https://equipo.nombre.ts.net")},singleLine=true)
     OutlinedTextField(user,{user=it;onUser(it)},Modifier.fillMaxWidth(),label={Text("Usuario")},singleLine=true)
     OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},Modifier.fillMaxWidth(),label={Text("PIN de 6 dígitos")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
     if(error.isNotBlank()) Text(error,color=Color(0xFFB3261E),fontSize=12.sp)
     Button(onClick={onLogin(url,user,pin)},Modifier.fillMaxWidth().height(49.dp),enabled=!busy&&url.isNotBlank()&&user.isNotBlank()&&pin.length==6) {
      if(busy) CircularProgressIndicator(Modifier.size(18.dp),color=Color.White,strokeWidth=2.dp) else Text("Conectar y entrar")
     }
     Text("El PIN no se guarda. El token de sesión se cifra con Android Keystore.",fontSize=10.sp,color=Muted)
    }
   }
  }
 }
}

@Composable
private fun DashboardView(data:JSONObject?,open:()->Unit) {
 val c=data?.optJSONObject("licenses")
 LazyColumn(Modifier.fillMaxSize().padding(horizontal=17.dp),contentPadding=PaddingValues(vertical=17.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  item { Text("Resumen general",fontSize=23.sp,fontWeight=FontWeight.Bold);Text("Estado de tu ecosistema eShok",color=Muted,fontSize=12.sp) }
  item { Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
   Metric("Licencias",c?.optInt("total")?:0,Icons.Default.Key,Modifier.weight(1f))
   Metric("Activadas",c?.optInt("activated")?:0,Icons.Default.VerifiedUser,Modifier.weight(1f))
  } }
  item { Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
   Metric("Disponibles",c?.optInt("available")?:0,Icons.Default.CheckCircle,Modifier.weight(1f))
   Metric("Bloqueadas",c?.optInt("revoked")?:0,Icons.Default.Block,Modifier.weight(1f))
  } }
  item { Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
   Column(Modifier.padding(16.dp)) {
    Text("Servidor principal",fontWeight=FontWeight.Bold)
    InfoLine("Administrador",data?.optString("admin","—")?:"—")
    InfoLine("Productos activos",data?.optString("active_products","—")?:"—")
    InfoLine("Hora del servidor",data?.optString("server_time","—")?:"—")
    Spacer(Modifier.height(8.dp));OutlinedButton(onClick=open,Modifier.fillMaxWidth()){Text("Administrar licencias")}
   }
  } }
  item { Text("Actividad reciente",fontWeight=FontWeight.Bold,fontSize=17.sp) }
  val recent=data?.optJSONArray("recent_events")?:JSONArray()
  items(recent.length()){i->EventCard(recent.optJSONObject(i)?:JSONObject())}
 }
}

@Composable
private fun Metric(label:String,value:Int,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier) {
 Card(modifier,colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(17.dp)) {
  Column(Modifier.padding(14.dp)){Icon(icon,null,tint=Purple);Spacer(Modifier.height(8.dp));Text("$value",fontSize=27.sp,fontWeight=FontWeight.Bold);Text(label,color=Muted,fontSize=11.sp)}
 }
}

@Composable
private fun LicensesView(rows:JSONArray, products:JSONArray, profiles:JSONArray,
 onSelect:(JSONObject)->Unit, onCreate:()->Unit) {
 var search by remember { mutableStateOf("") }
 val all=(0 until rows.length()).mapNotNull{rows.optJSONObject(it)}
 val filtered=all.filter{
  it.optString("subject").contains(search,true)||
   it.optString("product_code").contains(search,true)||
   it.optString("license_id",it.optString("id")).contains(search,true)
 }
 Column(Modifier.fillMaxSize()) {
  Column(Modifier.padding(horizontal=17.dp,vertical=12.dp)) {
   Text("Licencias",fontSize=23.sp,fontWeight=FontWeight.Bold)
   Text("Emite y administra licencias del servidor",color=Muted,fontSize=11.sp)
   Spacer(Modifier.height(10.dp))
  }
  Row(Modifier.fillMaxWidth().padding(horizontal=17.dp),verticalAlignment=Alignment.CenterVertically) {
   OutlinedTextField(search,{search=it},Modifier.weight(1f),placeholder={Text("Buscar cliente, producto o ID")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true)
   Spacer(Modifier.width(8.dp))
   Button(onClick=onCreate){Icon(Icons.Default.Add,null);Text("Nueva licencia")}
  }
  LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(17.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
   items(filtered){LicenseRow(it){onSelect(it)}}
   if(filtered.isEmpty())item{Empty("No hay licencias coincidentes.")}
  }
 }
}

@Composable
private fun ProductDialog(close:()->Unit, submit:(JSONObject)->Unit) {
 var code by remember { mutableStateOf("") };var name by remember { mutableStateOf("") };var grace by remember { mutableStateOf("7") }
 AlertDialog(onDismissRequest=close,title={Text("Registrar producto")},text={
  Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
   OutlinedTextField(code,{code=it},label={Text("Código único")},singleLine=true)
   OutlinedTextField(name,{name=it},label={Text("Nombre del producto")},singleLine=true)
   OutlinedTextField(grace,{grace=it.filter(Char::isDigit).take(2)},label={Text("Gracia offline (0 a 30 días)")},singleLine=true)
  }
 },confirmButton={TextButton(enabled=code.length>=2&&name.isNotBlank()&&(grace.toIntOrNull()?:-1) in 0..30,onClick={
  submit(JSONObject().put("code",code.trim()).put("name",name.trim()).put("offline_grace_days",grace.toIntOrNull()?:7))
 }){Text("Crear producto")}},dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun LicenseRow(item:JSONObject,onClick:()->Unit) {
 val id=item.optString("license_id",item.optString("id"))
 Card(Modifier.fillMaxWidth().clickable{onClick()},colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(15.dp)) {
  Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
   Surface(color=Lilac.copy(alpha=.32f),shape=RoundedCornerShape(11.dp),modifier=Modifier.size(40.dp)){Box(contentAlignment=Alignment.Center){Icon(Icons.Default.Key,null,tint=Purple)}}
   Spacer(Modifier.width(10.dp))
   Column(Modifier.weight(1f)){
    Text(item.optString("subject","Sin titular"),fontWeight=FontWeight.SemiBold)
    Text(item.optString("product_code")+" · "+id,fontSize=10.sp,color=Muted)
    Text(item.optString("license_profile_name","Configuración manual"),fontSize=10.sp,color=Purple)
    Text("Vence: "+item.optString("expires_at","—"),fontSize=10.sp,color=Muted)
   }
   Pill(item.optString("status"));Icon(Icons.Default.ChevronRight,null,tint=Muted)
  }
 }
}

@Composable
private fun Pill(status:String) {
 val label=when(status){"active"->"ACTIVA";"revoked"->"BLOQUEADA";"expired"->"VENCIDA";"pending"->"PENDIENTE";else->status.uppercase()}
 val color=when(status){"active"->Color(0xFF21865A);"revoked"->Color(0xFFB3261E);"expired"->Color(0xFF9A6B16);else->Muted}
 Surface(color=color.copy(alpha=.10f),shape=RoundedCornerShape(40.dp)){Text(label,Modifier.padding(horizontal=8.dp,vertical=5.dp),fontSize=9.sp,color=color,fontWeight=FontWeight.Bold)}
}

@Composable
private fun LicenseDetail(item:JSONObject,onBack:()->Unit,onRefresh:(String)->Unit,onAction:(String,String,String,JSONObject?)->Unit) {
 var dialog by remember { mutableStateOf("") };var value by remember { mutableStateOf("") };var paymentRef by remember { mutableStateOf("") };var adminPin by remember { mutableStateOf("") };var paid by remember { mutableStateOf(false) };var resultKey by remember { mutableStateOf("") }
 val id=item.optString("license_id",item.optString("id"));val branches=item.optJSONArray("enterprise_branches")?:JSONArray()
 LazyColumn(Modifier.fillMaxSize().padding(horizontal=17.dp),contentPadding=PaddingValues(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
  item { TextButton(onClick=onBack){Icon(Icons.Default.ArrowBack,null);Text("Volver")}
   Text(item.optString("subject","Licencia"),fontSize=22.sp,fontWeight=FontWeight.Bold)
   Text("${item.optString("product_code")} · $id",color=Muted,fontSize=11.sp)
  }
  item { Card(colors=CardDefaults.cardColors(containerColor=Color.White)) { Column(Modifier.padding(15.dp)) {
   Row(verticalAlignment=Alignment.CenterVertically){Text("Estado",Modifier.weight(1f),color=Muted);Pill(item.optString("status"))}
   InfoLine("Perfil",item.optString("license_profile_name","Configuración manual"))
   InfoLine("Modalidad",when(item.optString("license_mode")) {
    "single_device" -> "Individual"
    "multi_device" -> "Multidispositivo"
    "multi_branch" -> "Multisucursal"
    "custom" -> "Personalizada"
    else -> "Estándar"
   })
   InfoLine("Dispositivos máximos",item.optString("max_devices_total",item.optString("max_activations","1")))
   InfoLine("Emitida",item.optString("issued_at","—"));InfoLine("Vencimiento",item.optString("expires_at","—"))
   InfoLine("Activaciones","${item.optInt("active_activations")} / ${item.optInt("max_activations")}")
   InfoLine("Sucursales activas",item.optString("active_branches","0"));InfoLine("Dispositivos activos",item.optString("active_devices","0"))
   val features=item.optJSONArray("features")
   val featureText=if(features==null||features.length()==0) "Sin capacidades adicionales"
    else (0 until features.length()).map { features.optString(it) }.joinToString(", ")
   InfoLine("Capacidades",featureText)
  } } }
  item { Text("Acciones administrativas",fontWeight=FontWeight.Bold,fontSize=16.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
    OutlinedButton(onClick={dialog="renew";value=""},Modifier.weight(1f)){Text("Renovar")}
    if(!item.optString("product_code").equals("eshokfix",true)) OutlinedButton(onClick={dialog="release";value=""},Modifier.weight(1f)){Text("Liberar")}
   }
   Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){OutlinedButton(onClick={dialog="reveal";value=""},Modifier.weight(1f)){Text("Consultar clave")};OutlinedButton(onClick={dialog="reissue"},Modifier.weight(1f)){Text("Nueva clave")}}
   Button(onClick={dialog="revoke";value=""},Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB3261E))){Text("Bloquear / revocar")}
   if(item.optString("status")=="revoked") OutlinedButton(onClick={dialog="delete";value=""},Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFB3261E))){Text("Eliminar licencia bloqueada")}
  }
  if(resultKey.isNotBlank()) item { Card(colors=CardDefaults.cardColors(containerColor=Lilac.copy(alpha=.25f))){Column(Modifier.padding(13.dp)){Text("Clave comercial",fontWeight=FontWeight.Bold);Text(resultKey,color=Purple,fontWeight=FontWeight.Bold,fontSize=17.sp)}}}
  item { Text("Sucursales y dispositivos",fontWeight=FontWeight.Bold,fontSize=16.sp) }
  items(branches.length()){i->
   val branch=branches.optJSONObject(i)?:JSONObject();val devices=branch.optJSONArray("devices")?:JSONArray()
   Card(colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(13.dp)){
    Text(branch.optString("name",branch.optString("branch_name","Sucursal")),fontWeight=FontWeight.SemiBold)
    Text("Estado: ${branch.optString("status")} · ${branch.optString("id")}",fontSize=10.sp,color=Muted)
    for(j in 0 until devices.length()) {
     val d=devices.optJSONObject(j)?:JSONObject()
     Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
      Column(Modifier.weight(1f)){Text(d.optString("device_label","Dispositivo"),fontSize=12.sp);Text(d.optString("installation_id"),fontSize=9.sp,color=Muted)}
      if(d.optString("revoked_at").isBlank()) {
       if(d.optInt("is_primary_device")==1) TextButton(onClick={dialog="primary:${d.optString("id")}";value="";paymentRef="";adminPin="";paid=false}){Text("Liberar principal",color=Purple)}
       else TextButton(onClick={dialog="device:${d.optString("id")}";value=""}){Text("Revocar",color=Color(0xFFB3261E))}
      }
     }
    }
    if(branch.optString("role")!="primary"&&branch.optString("status")=="active") TextButton(onClick={dialog="branch:${branch.optString("id")}";value=""}){Text("Revocar sucursal",color=Color(0xFFB3261E))}
   }}
  }
  item { OutlinedButton(onClick={onRefresh(id)},Modifier.fillMaxWidth()){Icon(Icons.Default.Refresh,null);Text("Actualizar detalle")} }
 }
 if(dialog.isNotBlank()) {
  val title=when {
   dialog=="renew"->"Renovar licencia";dialog=="release"->"Liberar licencia"
   dialog=="reveal"->"Consultar clave";dialog=="reissue"->"Nueva clave comercial"
   dialog=="revoke"->"Revocar licencia";dialog=="delete"->"Eliminar licencia bloqueada"
   dialog.startsWith("primary:")->"Liberar dispositivo principal"
   dialog.startsWith("branch:")->"Revocar sucursal";else->"Revocar dispositivo"
  }
  val hint=when(dialog){"renew"->"Fecha ISO 8601: 2027-12-31T23:59:59Z";"reveal"->"PIN administrativo";else->"Motivo de la operación"}
  AlertDialog(onDismissRequest={dialog=""},title={Text(title)},text={
   when {
    dialog=="reissue" -> Text("La clave anterior dejará de autorizar nuevas activaciones.")
    dialog.startsWith("primary:") -> Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
     OutlinedTextField(value,{value=it},label={Text("Motivo de liberación")})
     OutlinedTextField(paymentRef,{paymentRef=it},label={Text("Referencia del pago")})
     OutlinedTextField(adminPin,{adminPin=it.filter(Char::isDigit).take(6)},label={Text("PIN administrativo")},
      visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
     Row(verticalAlignment=Alignment.CenterVertically){Checkbox(paid,{paid=it});Text("Confirmo que el pago fue recibido",fontSize=11.sp)}
    }
    else -> OutlinedTextField(value,{value=it},label={Text(hint)},singleLine=dialog=="reveal",
     visualTransformation=if(dialog=="reveal") PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
   }
  },confirmButton={TextButton(enabled=when {
   dialog=="reveal" -> value.length==6
   dialog=="renew" -> value.isNotBlank()
   dialog=="delete" -> value.length>=5
   dialog.startsWith("primary:") -> paid && value.length>=5 && paymentRef.length>=3 && adminPin.length==6
   else -> true
  },onClick={
   val a=dialog;val v=value;dialog=""
   when(a) {
    "renew"->onAction("Licencia renovada.","licenses/$id/renew","POST",JSONObject().put("expires_at",v))
    "release"->onAction("Licencia liberada.","licenses/$id/release","POST",JSONObject().put("reason",v))
    "reveal"->onAction("Consulta registrada en auditoría.","licenses/$id/reveal-key","POST",JSONObject().put("pin",v))
    "reissue"->onAction("Nueva clave generada.","licenses/$id/reissue-key","POST",JSONObject())
    "revoke"->onAction("Licencia revocada.","licenses/$id/revoke","POST",JSONObject().put("reason",v))
    "delete"->onAction("Licencia bloqueada eliminada con auditoría.","licenses/$id","DELETE",JSONObject().put("confirm",true).put("reason",v))
    else->when {
     a.startsWith("primary:")->onAction("Dispositivo principal liberado.","licenses/$id/devices/${a.substringAfter(":")}/release-primary","POST",
      JSONObject().put("payment_confirmed",true).put("payment_reference",paymentRef).put("reason",v).put("pin",adminPin))
     a.startsWith("branch:")->onAction("Sucursal revocada.","licenses/$id/branches/${a.substringAfter(":")}/revoke","POST",JSONObject().put("reason",v))
     else->onAction("Dispositivo revocado.","licenses/$id/devices/${a.substringAfter(":")}/revoke","POST",JSONObject().put("reason",v))
    }
   }
  }){Text("Confirmar")}},dismissButton={TextButton(onClick={dialog=""}){Text("Cancelar")}})
 }
}

@Composable
private fun CompaniesView(licenses:JSONArray,registrations:JSONArray,onSelect:(JSONObject)->Unit,onReject:(String)->Unit) {
 var pending by remember { mutableStateOf(false) }
 val companies=(0 until licenses.length()).mapNotNull{licenses.optJSONObject(it)}.filter{it.optString("product_code").equals("eshokfix",true)}
 Column(Modifier.fillMaxSize()) {
  Column(Modifier.padding(17.dp)){Text("Empresas y dispositivos",fontSize=22.sp,fontWeight=FontWeight.Bold)
   Text("Administra sucursales y equipos desde cada licencia empresarial.",color=Muted,fontSize=11.sp)
   Spacer(Modifier.height(8.dp));OutlinedButton(onClick={pending=!pending},Modifier.fillMaxWidth()){Text(if(pending)"Ver empresas" else "Solicitudes de registro (${registrations.length()})")}
  }
  if(pending) LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=17.dp)) {
   items(registrations.length()){i->val r=registrations.optJSONObject(i)?:JSONObject()
    Card(Modifier.fillMaxWidth().padding(bottom=8.dp),colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(13.dp)){
     Text(r.optString("device_label","Dispositivo pendiente"),fontWeight=FontWeight.Bold);Text(r.optString("license_id"),fontSize=10.sp,color=Muted)
     TextButton(onClick={onReject(r.optString("id"))}){Text("Rechazar solicitud")}
    }}
   }
   if(registrations.length()==0)item{Empty("No hay solicitudes pendientes.")}
  } else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=17.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
   items(companies){LicenseRow(it){onSelect(it)}}
   if(companies.isEmpty())item{Empty("No se encontraron licencias empresariales eShokFix.")}
  }
 }
}

@Composable
private fun AuditView(events:JSONArray) {
 LazyColumn(Modifier.fillMaxSize().padding(17.dp),contentPadding=PaddingValues(bottom=15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
  item{Text("Auditoría",fontSize=23.sp,fontWeight=FontWeight.Bold);Text("Registro central de operaciones administrativas",fontSize=11.sp,color=Muted)}
  items(events.length()){i->EventCard(events.optJSONObject(i)?:JSONObject())}
  if(events.length()==0)item{Empty("No hay eventos para mostrar.")}
 }
}

@Composable
private fun EventCard(e:JSONObject) {
 Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(13.dp)) {
  Column(Modifier.fillMaxWidth().padding(12.dp)){
   Text(e.optString("event_type",e.optString("event","Operación")),fontWeight=FontWeight.SemiBold,fontSize=13.sp)
   Text(e.optString("created_at",e.optString("occurred_at","—")),fontSize=10.sp,color=Muted)
   Text(e.optString("subject",e.optString("license_id",e.optString("details",""))),fontSize=11.sp,color=Muted)
  }
 }
}

@Composable
private fun SettingsView(url:String,server:JSONObject?,logout:()->Unit,onChange:(String,String)->Unit) {
 var change by remember { mutableStateOf(false) };var old by remember { mutableStateOf("") };var next by remember { mutableStateOf("") }
 LazyColumn(Modifier.fillMaxSize().padding(17.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
  item{Text("Configuración",fontSize=23.sp,fontWeight=FontWeight.Bold);Text("Conexión y seguridad",color=Muted,fontSize=11.sp)}
  item{Card(colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(15.dp)){
   Text("Servidor remoto",fontWeight=FontWeight.Bold);InfoLine("URL HTTPS",url)
   InfoLine("Servicio",server?.optString("service","—")?:"—");InfoLine("Estado",server?.optString("status","—")?:"—")
   val gateway=server?.optJSONObject("remote_gateway")
   InfoLine("Gateway HTTPS",gateway?.optString("status","—")?:"—")
   InfoLine("URL pública",gateway?.optString("url","—")?:"—")
   InfoLine("Versión",server?.optString("version","—")?:"—")
  }}}
  item{OutlinedButton(onClick={change=true},Modifier.fillMaxWidth()){Text("Cambiar PIN administrativo")}}
  item{Button(onClick=logout,Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB3261E))){Icon(Icons.Default.Logout,null);Text("Cerrar sesión")}}
 }
 if(change) AlertDialog(onDismissRequest={change=false},title={Text("Cambiar PIN")},text={
  Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(old,{old=it.filter(Char::isDigit).take(6)},label={Text("PIN actual")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
   OutlinedTextField(next,{next=it.filter(Char::isDigit).take(6)},label={Text("PIN nuevo")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
  }
 },confirmButton={TextButton(enabled=old.length==6&&next.length==6,onClick={change=false;onChange(old,next)}){Text("Guardar")}},
 dismissButton={TextButton(onClick={change=false}){Text("Cancelar")}})
}

@Composable
private fun IssueDialog(
    products: JSONArray,
    profiles: JSONArray,
    close: () -> Unit,
    submit: (JSONObject) -> Unit,
) {
    val productOptions = (0 until products.length())
        .mapNotNull { products.optJSONObject(it) }
    var product by remember(products) {
        mutableStateOf(
            productOptions.firstOrNull { it.optString("code") == "eshokfix" }
                ?.optString("code")
                ?: productOptions.firstOrNull()?.optString("code")
                ?: "eshokfix"
        )
    }
    val profileOptions = (0 until profiles.length())
        .mapNotNull { profiles.optJSONObject(it) }
        .filter {
            it.optString("product_code").equals("eshokfix", true) &&
                it.optString("status") == "active" &&
                !it.optString("code").startsWith("legacy-")
        }
    var profileId by remember(profiles) {
        mutableStateOf(
            profileOptions.firstOrNull { it.optString("code") == "individual" }
                ?.optString("id")
                ?: ""
        )
    }
    var productExpanded by remember { mutableStateOf(false) }
    var profileExpanded by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var activations by remember { mutableStateOf("1") }
    var paid by remember { mutableStateOf(false) }

    val isEShokFix = product.equals("eshokfix", true)
    val selectedProfile = profileOptions.firstOrNull {
        it.optString("id") == profileId
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Emitir licencia") },
        text = {
            Column(
                Modifier.heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { productExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            productOptions.firstOrNull {
                                it.optString("code") == product
                            }?.optString("name") ?: product
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Default.ExpandMore, null)
                    }
                    DropdownMenu(
                        expanded = productExpanded,
                        onDismissRequest = { productExpanded = false },
                    ) {
                        productOptions.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text(item.optString("name", item.optString("code")))
                                },
                                onClick = {
                                    product = item.optString("code")
                                    if (!product.equals("eshokfix", true)) {
                                        profileId = ""
                                    }
                                    productExpanded = false
                                },
                            )
                        }
                    }
                }

                if (isEShokFix && profileOptions.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { profileExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Layers, null)
                            Spacer(Modifier.width(8.dp))
                            Text(selectedProfile?.optString("name") ?: "Selecciona un perfil")
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Default.ExpandMore, null)
                        }
                        DropdownMenu(
                            expanded = profileExpanded,
                            onDismissRequest = { profileExpanded = false },
                        ) {
                            profileOptions.forEach { profile ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                profile.optString("name"),
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                profile.optString("license_mode") + " · " +
                                                    profile.optString("max_devices_total") +
                                                    " dispositivos",
                                                fontSize = 10.sp,
                                                color = Muted,
                                            )
                                        }
                                    },
                                    onClick = {
                                        profileId = profile.optString("id")
                                        profileExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    if (selectedProfile != null) {
                        Text(
                            selectedProfile.optString(
                                "description",
                                "Perfil administrado desde App Manager PC.",
                            ),
                            fontSize = 11.sp,
                            color = Muted,
                        )
                        Text(
                            selectedProfile.optString("max_branches", "1") +
                                " sucursal(es) · " +
                                selectedProfile.optString("max_devices_total", "1") +
                                " dispositivos · " +
                                selectedProfile.optString("max_devices_per_branch", "1") +
                                " por sucursal",
                            fontSize = 11.sp,
                            color = Purple,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                if (isEShokFix && profileOptions.isEmpty()) {
                    Text(
                        "No hay perfiles activos para eShokFix. " +
                            "Configúralos desde App Manager en la PC.",
                        fontSize = 11.sp,
                        color = Color(0xFF9A5A12),
                    )
                }

                OutlinedTextField(
                    subject,
                    { subject = it },
                    label = { Text("Cliente / empresa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    note,
                    { note = it },
                    label = { Text("Nota (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!isEShokFix) {
                    OutlinedTextField(
                        activations,
                        { activations = it.filter(Char::isDigit) },
                        label = { Text("Activaciones") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(paid, { paid = it })
                    Text("Confirmo que recibí el pago", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = subject.isNotBlank() && paid &&
                    (!isEShokFix || selectedProfile != null),
                onClick = {
                    val payload = JSONObject()
                        .put(
                            "product_code",
                            selectedProfile?.optString("product_code") ?: product.trim(),
                        )
                        .put("subject", subject.trim())
                        .put("sale_note", note.trim())
                        .put("payment_confirmed", true)
                        .put("permissions", JSONArray().put("use").put("updates"))

                    if (selectedProfile != null) {
                        payload.put("license_profile_id", selectedProfile.optString("id"))
                    } else if (!isEShokFix) {
                        payload.put("max_activations", activations.toIntOrNull() ?: 1)
                    }
                    submit(payload)
                },
            ) {
                Text("Emitir")
            }
        },
        dismissButton = {
            TextButton(onClick = close) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun InfoLine(label:String,value:String) {
 Row(Modifier.fillMaxWidth().padding(top=7.dp),verticalAlignment=Alignment.Top){
  Text(label,Modifier.weight(.42f),fontSize=11.sp,color=Muted);Text(value.ifBlank{"—"},Modifier.weight(.58f),fontSize=11.sp,fontWeight=FontWeight.Medium)
 }
}
@Composable
private fun NoticeBar(text:String,bad:Boolean,close:()->Unit) {
 Row(Modifier.fillMaxWidth().background(if(bad)Color(0xFFFFEBEE) else Color(0xFFE9F6EF)).padding(9.dp),verticalAlignment=Alignment.CenterVertically){
  SelectionContainer(Modifier.weight(1f)) { Text(text,fontSize=11.sp,color=if(bad)Color(0xFFB3261E) else Color(0xFF176B43)) }
  IconButton(onClick=close,modifier=Modifier.size(26.dp)){Icon(Icons.Default.Close,null,modifier=Modifier.size(15.dp))}
 }
}
@Composable
private fun Empty(text:String) {
 Column(Modifier.fillMaxWidth().padding(25.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Icon(Icons.Default.Inbox,null,tint=Lilac,modifier=Modifier.size(35.dp));Spacer(Modifier.height(7.dp));Text(text,color=Muted,fontSize=12.sp)
 }
}
