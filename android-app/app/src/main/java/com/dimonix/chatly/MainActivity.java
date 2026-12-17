package com.dimonix.chatly;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.util.*;

public class MainActivity extends Activity {
    private final int bg=0xfff0f2f5,panel=0xffffffff,purple=0xff0077ff,muted=0xff818c99,textPrimary=0xff222222;
    private FirebaseAuth auth; private FirebaseFirestore db;
    private ListenerRegistration chatsListener,messagesListener,incomingCallsListener; private String pendingIncomingCallId;
    private LinearLayout root,body,toolbar; private String activeChatId,activeName;
    private EditText emailInput,passwordInput,messageInput,searchInput;
    private TextView statusView; private ScrollView scroll;
    private Spinner effectSpinner,expirySpinner;
    private static final int PICK_IMAGE=302,PICK_VIDEO=303,CAPTURE_IMAGE=301,PICK_AVATAR=304;
    private String selectedEffect="none"; private long selectedExpiry=0;

    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color==Color.WHITE?textPrimary:color);v.setGravity(Gravity.CENTER_VERTICAL);if(bold)v.setTypeface(null,Typeface.BOLD);return v;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int a,int b,int c,int d){v.setPadding(dp(a),dp(b),dp(c),dp(d));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    Button button(String label){Button b=new Button(this);b.setText(label);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setBackground(shape(purple,14));return b;}

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(FirebaseApp.getApps(this).isEmpty())FirebaseApp.initializeApp(this);
        PushNotifications.ensurePermission(this);
        auth=FirebaseAuth.getInstance();db=FirebaseFirestore.getInstance();
        if(auth.getCurrentUser()==null)showLogin();else { PushNotifications.registerToken(this); String requestedChatId=getIntent().getStringExtra("openChatId"); if(requestedChatId!=null&&!requestedChatId.isEmpty())openChatById(requestedChatId);else showChats(); }
    }
    private void base(){
        root=column();root.setBackgroundColor(bg);setContentView(root);
        if(android.os.Build.VERSION.SDK_INT>=30){root.setOnApplyWindowInsetsListener((v,insets)->{
            int top=insets.getInsets(android.view.WindowInsets.Type.statusBars()).top;
            int bottom=insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
            v.setPadding(0,top,0,bottom);return insets;});}
        else root.setFitsSystemWindows(true);
        root.requestApplyInsets();
    }

    private void showLogin(){
        base();
        LinearLayout wrap=column();pad(wrap,24,24,24,24);wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(text("◈  Chatly",32,Color.WHITE,true));
        wrap.addView(text("Твои друзья всегда рядом",15,muted,false));
        TextView note=text("Войди с теми же данными, которые используешь в Chatly ID.",15,Color.WHITE,false);
        note.setPadding(0,dp(22),0,dp(22));wrap.addView(note);
        emailInput=new EditText(this);emailInput.setSingleLine(true);emailInput.setHint("Email аккаунта Chatly ID");
        emailInput.setTextColor(0xff222222);emailInput.setHintTextColor(muted);emailInput.setInputType(33);
        emailInput.setBackground(shape(panel,14));pad(emailInput,15,0,15,0);
        LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,dp(54));ep.bottomMargin=dp(12);wrap.addView(emailInput,ep);
        passwordInput=new EditText(this);passwordInput.setSingleLine(true);passwordInput.setHint("Пароль");
        passwordInput.setTextColor(-1);passwordInput.setHintTextColor(muted);passwordInput.setInputType(129);
        passwordInput.setBackground(shape(panel,14));pad(passwordInput,15,0,15,0);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(54));pp.bottomMargin=dp(16);wrap.addView(passwordInput,pp);
        Button login=button("Войти в Chatly");wrap.addView(login,new LinearLayout.LayoutParams(-1,dp(52)));
        statusView=text("",13,0xffffb6c1,false);statusView.setPadding(0,dp(12),0,0);wrap.addView(statusView);
        TextView hint=text("Используется тот же Firebase-аккаунт Chatly ID. Если вход не проходит, здесь появится причина.",12,muted,false);
        hint.setPadding(0,dp(15),0,0);wrap.addView(hint);
        root.addView(wrap,new LinearLayout.LayoutParams(-1,-1));
        login.setOnClickListener(v->{
            String e=emailInput.getText().toString().trim(),p=passwordInput.getText().toString();
            if(e.isEmpty()||p.isEmpty()){statusView.setText("Заполни email и пароль.");return;}
            login.setEnabled(false);statusView.setText("Подключаемся к Chatly ID…");
            auth.signInWithEmailAndPassword(e,p).addOnCompleteListener(task->{
                login.setEnabled(true);
                if(task.isSuccessful()){
                    PushNotifications.registerToken(this);
                    toast("Вход выполнен");
                    showChats();
                }else{
                    String reason=task.getException()!=null?task.getException().getLocalizedMessage():"Проверь email и пароль";
                    statusView.setText("Не удалось войти: "+reason);
                }
            });
        });
    }

    private void header(String title,boolean back){
        toolbar=row();pad(toolbar,12,8,12,8);toolbar.setBackgroundColor(panel);
        if(back){
            TextView b=text("‹",32,0xff0077ff,true);b.setGravity(Gravity.CENTER);
            toolbar.addView(b,new LinearLayout.LayoutParams(dp(42),dp(48)));
            b.setOnClickListener(v->showChats());
        }
        TextView name=text(title,19,0xff222222,true);
        toolbar.addView(name,new LinearLayout.LayoutParams(0,dp(48),1));
        if(activeChatId!=null){Button call=button("📞");call.setTextSize(17);call.setBackground(shape(0xff0077ff,50));toolbar.addView(call,new LinearLayout.LayoutParams(dp(42),dp(42)));call.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Позвонить").setItems(new String[]{"📞 Аудиозвонок","🎥 Видеозвонок"},(d,which)->startNativeCall(which==1?"video":"audio")).show());}
        Button menu=button("⋮");menu.setTextSize(22);menu.setBackground(shape(0xff39304f,50));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(40),dp(42));mp.leftMargin=dp(4);toolbar.addView(menu,mp);
        menu.setOnClickListener(v->{android.widget.PopupMenu popup=new android.widget.PopupMenu(this,menu);if(activeChatId!=null){popup.getMenu().add("Настройки чата");popup.getMenu().add("Информация о чате");popup.getMenu().add("Обновить сообщения");}popup.getMenu().add("Настройки приложения");popup.getMenu().add("Выйти из аккаунта");popup.setOnMenuItemClickListener(item->{String t=item.getTitle().toString();if(t.equals("Настройки приложения")){showSettings();return true;}if(t.equals("Выйти из аккаунта")){logoutNow();return true;}if(t.equals("Настройки чата")){showChatSettings();return true;}if(t.equals("Информация о чате")){new AlertDialog.Builder(this).setTitle("Информация о чате").setMessage("Chatly ID: @"+activeName+"\nID переписки: "+activeChatId).setPositiveButton("Закрыть",null).show();return true;}if(t.equals("Обновить сообщения")){openChat(activeChatId,null,activeName);return true;}return false;});popup.show();});
        Button logout=button("Выйти");logout.setTextSize(11);logout.setBackground(shape(0xff39304f,12));
        toolbar.addView(logout,new LinearLayout.LayoutParams(dp(64),dp(42)));
        logout.setOnClickListener(v->logoutNow());
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
    }

    private void openChatById(String chatId){
        db.collection("chats").document(chatId).get().addOnSuccessListener(chat->{
            if(!chat.exists()){showChats();toast("Переписка не найдена.");return;}
            List<String> members=(List<String>)chat.get("members");
            String otherUid=null;
            if(members!=null)for(String member:members)if(!member.equals(auth.getUid()))otherUid=member;
            if(otherUid==null){showChats();toast("Не удалось определить собеседника.");return;}
            final String targetUid=otherUid;
            db.collection("users").document(targetUid).get().addOnSuccessListener(profile->{
                String username=profile.exists()?profile.getString("username"):"Собеседник";
                openChat(chatId,targetUid,username==null?"Собеседник":username);
            }).addOnFailureListener(e->{showChats();toast("Не удалось открыть сообщения: "+friendlyError(e));});
        }).addOnFailureListener(e->{showChats();toast("Не удалось открыть чат: "+friendlyError(e));});
    }

    private void startNativeCall(String mediaType){
        if(activeChatId==null||auth.getCurrentUser()==null){toast("Сначала открой переписку.");return;}
        db.collection("chats").document(activeChatId).get().addOnSuccessListener(chat->{
            List<String> members=(List<String>)chat.get("members");
            String remoteUid=null;
            if(members!=null)for(String member:members)if(!member.equals(auth.getUid()))remoteUid=member;
            if(remoteUid==null){toast("Не удалось определить собеседника.");return;}
            Intent intent=new Intent(this,CallActivity.class);
            intent.putExtra("outgoing",true);intent.putExtra("chatId",activeChatId);intent.putExtra("remoteUid",remoteUid);
            intent.putExtra("remoteName",activeName);intent.putExtra("mediaType",mediaType);
            startActivity(intent);
        }).addOnFailureListener(e->toast("Не удалось начать звонок: "+friendlyError(e)));
    }

    private void watchIncomingCalls(String chatId){
        if(incomingCallsListener!=null){incomingCallsListener.remove();incomingCallsListener=null;}
        if(auth.getCurrentUser()==null)return;
        String myUid=auth.getUid();
        incomingCallsListener=db.collection("calls").whereEqualTo("calleeUid",myUid).addSnapshotListener((snap,error)->{
            if(error!=null||snap==null||isFinishing())return;
            for(DocumentChange change:snap.getDocumentChanges()){
                if(change.getType()!=DocumentChange.Type.ADDED&&change.getType()!=DocumentChange.Type.MODIFIED)continue;
                DocumentSnapshot call=change.getDocument();String state=call.getString("status");
                String callChat=call.getString("chatId");String caller=call.getString("callerUid");
                if(!"ringing".equals(state)||!chatId.equals(callChat)||caller==null||caller.equals(myUid)||call.getId().equals(pendingIncomingCallId))continue;
                pendingIncomingCallId=call.getId();
                String callType="video".equals(call.getString("mediaType"))?"видеозвонок":"аудиозвонок";
                new AlertDialog.Builder(this).setTitle("Входящий "+callType)
                    .setMessage("Пользователь @"+(activeName==null?"Chatly":activeName)+" звонит вам.")
                    .setPositiveButton("Ответить",(d,w)->{
                        Intent intent=new Intent(this,CallActivity.class);intent.putExtra("outgoing",false);
                        intent.putExtra("callId",call.getId());intent.putExtra("chatId",chatId);
                        intent.putExtra("remoteUid",caller);intent.putExtra("remoteName",activeName);
                        intent.putExtra("mediaType","video".equals(call.getString("mediaType"))?"video":"audio");startActivity(intent);
                    }).setNegativeButton("Отклонить",(d,w)->db.collection("calls").document(call.getId()).update("status","rejected"))
                    .setOnCancelListener(d->{pendingIncomingCallId=null;}).show();
                break;
            }
        });
    }

    private void addBottomNav(String selected){
        LinearLayout nav=row();nav.setBackgroundColor(panel);pad(nav,5,5,5,5);
        String[] labels={"◫\nЧаты","⌕\nПоиск","●\nПрофиль","⚙\nНастройки"};String[] keys={"chats","search","profile","settings"};
        for(int i=0;i<keys.length;i++){final String key=keys[i];TextView item=text(labels[i],12,selected.equals(key)?0xff0077ff:muted,true);item.setGravity(Gravity.CENTER);item.setBackground(selected.equals(key)?shape(0xffe5f1ff,14):shape(panel,14));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1);lp.leftMargin=dp(2);lp.rightMargin=dp(2);nav.addView(item,lp);item.setOnClickListener(v->{if(key.equals("chats"))showChats();else if(key.equals("search"))showSearch();else if(key.equals("profile"))showProfile();else showSettings();});}
        root.addView(nav,new LinearLayout.LayoutParams(-1,-2));
    }
    private void showSearch(){activeChatId=null;base();header("Поиск",true);TextView hint=text("Найди друзей по Chatly ID",14,muted,false);pad(hint,18,18,18,8);root.addView(hint);LinearLayout line=row();pad(line,14,8,14,8);searchInput=new EditText(this);searchInput.setSingleLine(true);searchInput.setHint("Поиск по имени или Chatly ID");searchInput.setTextColor(Color.WHITE);searchInput.setHintTextColor(muted);searchInput.setBackground(shape(panel,14));pad(searchInput,12,0,12,0);line.addView(searchInput,new LinearLayout.LayoutParams(0,dp(50),1));Button find=button("Найти");LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(82),dp(50));p.leftMargin=dp(8);line.addView(find,p);root.addView(line);statusView=text("Введи Chatly ID без @",13,muted,false);pad(statusView,18,12,18,12);root.addView(statusView);find.setOnClickListener(v->startChatWithUsername());addBottomNav("search");}
    private void showProfile(){activeChatId=null;base();header("Профиль",true);LinearLayout content=column();pad(content,20,20,20,20);content.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);ImageView avatar=new ImageView(this);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(shape(0xff39304f,100));avatar.setClipToOutline(true);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(116),dp(116));ap.bottomMargin=dp(12);content.addView(avatar,ap);TextView username=text("Загрузка профиля…",19,Color.WHITE,true);username.setGravity(Gravity.CENTER);content.addView(username);TextView email=text(auth.getCurrentUser()!=null&&auth.getCurrentUser().getEmail()!=null?auth.getCurrentUser().getEmail():"Chatly ID",13,muted,false);email.setGravity(Gravity.CENTER);content.addView(email);Button change=button("Изменить аватарку");LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(48));cp.topMargin=dp(20);content.addView(change,cp);change.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_GET_CONTENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(Intent.createChooser(i,"Выбрать аватарку"),PICK_AVATAR);});Button logout=button("Выйти из аккаунта");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(10);content.addView(logout,lp);logout.setOnClickListener(v->logoutNow());root.addView(content,new LinearLayout.LayoutParams(-1,0,1));addBottomNav("profile");String uid=auth.getUid();db.collection("users").document(uid).get().addOnSuccessListener(doc->{if(doc.exists()){String n=doc.getString("username");username.setText(n==null?"Профиль Chatly":"@"+n);String photo=doc.getString("photoURL");if(photo!=null&&!photo.isEmpty())loadAvatar(avatar,photo);}else username.setText("Профиль не найден");}).addOnFailureListener(e->username.setText("Не удалось загрузить профиль: "+friendlyError(e)));}
    private void loadAvatar(ImageView view,String url){new Thread(()->{try{Bitmap bitmap=BitmapFactory.decodeStream(new URL(url).openStream());if(bitmap!=null)runOnUiThread(()->view.setImageBitmap(bitmap));}catch(Exception ignored){}}).start();}
    private String friendlyError(Exception e){String m=e==null?"":String.valueOf(e.getLocalizedMessage());String lower=m.toLowerCase(Locale.ROOT);if(lower.contains("offline")||lower.contains("unavailable")||lower.contains("network"))return "Клиент не подключён к Firebase. Проверь интернет и повтори попытку.";if(lower.contains("permission_denied")||lower.contains("permission denied"))return "Firebase отклонил доступ. Нужно проверить правила Firestore.";return m.isEmpty()?"Неизвестная ошибка":m;}

    private void logoutNow(){if(chatsListener!=null)chatsListener.remove();if(messagesListener!=null)messagesListener.remove();if(incomingCallsListener!=null)incomingCallsListener.remove();auth.signOut();showLogin();}

    private void showSettings(){
        activeChatId=null;base();header("Настройки",true);LinearLayout content=column();pad(content,18,18,18,18);
        content.addView(text("Оформление",16,Color.WHITE,true));String[] themes={"Тёмная","Pixel","Северное сияние","Полночь","Закат","Океан","Неон"};
        Spinner theme=new Spinner(this);theme.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,themes));content.addView(theme,new LinearLayout.LayoutParams(-1,dp(52)));
        content.addView(text("Уведомления",16,Color.WHITE,true));Switch notifications=new Switch(this);notifications.setText("Показывать уведомления");notifications.setTextColor(Color.WHITE);notifications.setChecked(getPreferences(0).getBoolean("notifications",true));notifications.setOnCheckedChangeListener((b,on)->getPreferences(0).edit().putBoolean("notifications",on).apply());content.addView(notifications);
        content.addView(text("Аккаунт",16,Color.WHITE,true));content.addView(text(auth.getCurrentUser()!=null&&auth.getCurrentUser().getEmail()!=null?auth.getCurrentUser().getEmail():"Chatly ID",14,muted,false));
        Button about=button("О приложении Chatly");content.addView(about,new LinearLayout.LayoutParams(-1,dp(48)));about.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Chatly для Android").setMessage("Нативный клиент Chatly. Переписки и сообщения синхронизируются с сайтом Chatly.").setPositiveButton("ОК",null).show());
        Button logout=button("Выйти из аккаунта");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(12);content.addView(logout,lp);logout.setOnClickListener(v->logoutNow());root.addView(content,new LinearLayout.LayoutParams(-1,0,1));addBottomNav("settings");
    }
    private void showChatSettings(){String[] effects={"Обычный","Голограмма","Свечение","Искры","Неон"};String[] values={"none","hologram","glow","sparkle","neon"};new AlertDialog.Builder(this).setTitle("Настройки чата").setItems(new String[]{"Эффект сообщений","Таймер сообщений","Тема чата"},(d,w)->{if(w==0)new AlertDialog.Builder(this).setTitle("Эффект").setSingleChoiceItems(effects,Math.max(0,Arrays.asList(values).indexOf(selectedEffect)),(x,n)->{selectedEffect=values[n];x.dismiss();}).setNegativeButton("Закрыть",null).show();else if(w==1)new AlertDialog.Builder(this).setTitle("Таймер").setSingleChoiceItems(new String[]{"Без таймера","1 минута","1 час","24 часа"},0,(x,n)->{selectedExpiry=n==1?60:n==2?3600:n==3?86400:0;x.dismiss();}).setNegativeButton("Закрыть",null).show();else new AlertDialog.Builder(this).setTitle("Тема чата").setItems(new String[]{"Pixel","Северное сияние","Полночь","Закат","Океан","Неон"},(x,n)->toast("Выбрана тема: "+new String[]{"Pixel","Северное сияние","Полночь","Закат","Океан","Неон"}[n])).show();}).setNegativeButton("Закрыть",null).show();}

    private void showChats(){
        if(chatsListener!=null){chatsListener.remove();chatsListener=null;}
        if(messagesListener!=null){messagesListener.remove();messagesListener=null;}
        activeChatId=null;base();FirebaseUser user=auth.getCurrentUser();
        if(user==null){showLogin();return;}
        String accountName=user.getEmail()==null?"Аккаунт Chatly":user.getEmail();
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(p->{if(p.exists()&&p.getString("username")!=null){}});
        header("Chatly",false);
        TextView sub=text("Ваши сообщения и друзья",12,muted,false);pad(sub,18,8,18,8);root.addView(sub);

        LinearLayout searchRow=row();pad(searchRow,14,8,14,8);
        searchInput=new EditText(this);searchInput.setSingleLine(true);searchInput.setHint("Поиск");
        searchInput.setTextColor(-1);searchInput.setHintTextColor(muted);searchInput.setBackground(shape(panel,14));pad(searchInput,12,0,12,0);
        searchRow.addView(searchInput,new LinearLayout.LayoutParams(0,dp(50),1));
        Button find=button("Найти");LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(86),dp(50));fp.leftMargin=dp(8);searchRow.addView(find,fp);
        find.setOnClickListener(v->startChatWithUsername());
        root.addView(searchRow,new LinearLayout.LayoutParams(-1,-2));

        TextView section=text("Чаты",20,0xff222222,true);pad(section,18,12,18,8);root.addView(section);
        statusView=text("Загружаем чаты…",13,muted,false);pad(statusView,18,4,18,8);root.addView(statusView);
        scroll=new ScrollView(this);body=column();pad(body,16,4,16,16);scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        addBottomNav("chats");

        chatsListener=db.collection("chats").whereArrayContains("members",user.getUid()).addSnapshotListener((snap,error)->{
            if(error!=null){statusView.setText("Ошибка загрузки чатов: "+friendlyError(error));return;}
            if(snap==null)return;
            body.removeAllViews();
            if(snap.isEmpty()){statusView.setText("Чатов пока нет. Введи Chatly ID пользователя выше, чтобы начать переписку.");return;}
            statusView.setText("Чатов: "+snap.size());
            List<DocumentSnapshot> docs=new ArrayList<>(snap.getDocuments());
            docs.sort((a,b)->{Timestamp ta=a.getTimestamp("lastMessageAt"),tb=b.getTimestamp("lastMessageAt");long x=ta==null?0:ta.toDate().getTime(),y=tb==null?0:tb.toDate().getTime();return Long.compare(y,x);});
            for(DocumentSnapshot d:docs){
                List<String> members=(List<String>)d.get("members");if(members==null)continue;
                String other=null;for(String uid:members)if(!uid.equals(user.getUid())){other=uid;break;}
                if(other!=null)addChatRow(d,other);
            }
        });
    }

    private void startChatWithUsername(){
        String username=searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        if(username.length()<3){toast("Введи Chatly ID (минимум 3 символа)");return;}
        statusView.setText("Ищем пользователя @"+username+"…");
        db.collection("usernames").document(username).get().addOnSuccessListener(nameDoc->{
            if(!nameDoc.exists()){searchUserFallback(username);return;}
            String targetUid=nameDoc.getString("uid");
            if(targetUid==null||targetUid.isEmpty()){statusView.setText("У профиля некорректная запись Chatly ID.");return;}
            if(targetUid.equals(auth.getUid())){statusView.setText("Это твой собственный аккаунт.");return;}
            List<String> ids=new ArrayList<>(Arrays.asList(auth.getUid(),targetUid));Collections.sort(ids);
            String chatId=ids.get(0)+"__"+ids.get(1);
            DocumentReference chatRef=db.collection("chats").document(chatId);
            db.runTransaction(transaction->{
                DocumentSnapshot existing=transaction.get(chatRef);
                if(!existing.exists()) {Map<String,Object> data=new HashMap<>();data.put("members",ids);data.put("createdAt",FieldValue.serverTimestamp());transaction.set(chatRef,data);}
                return null;
            }).addOnSuccessListener(v->{openChat(chatId,targetUid,username);})
              .addOnFailureListener(e->statusView.setText("Не удалось создать чат: "+friendlyError(e)));
        }).addOnFailureListener(e->statusView.setText("Ошибка поиска: "+friendlyError(e)));
    }

    private void searchUserFallback(String username){db.collection("users").whereEqualTo("username",username).limit(1).get().addOnSuccessListener(users->{if(users.isEmpty()){statusView.setText("Пользователь @"+username+" не найден. Проверь написание Chatly ID.");return;}String uid=users.getDocuments().get(0).getId();openChatForUser(username,uid);}).addOnFailureListener(e->statusView.setText("Не удалось найти пользователя: "+friendlyError(e)));}
    private void openChatForUser(String username,String targetUid){if(targetUid.equals(auth.getUid())){statusView.setText("Это твой собственный аккаунт.");return;}List<String> ids=new ArrayList<>(Arrays.asList(auth.getUid(),targetUid));Collections.sort(ids);String id=ids.get(0)+"__"+ids.get(1);DocumentReference ref=db.collection("chats").document(id);db.runTransaction(tx->{DocumentSnapshot d=tx.get(ref);if(!d.exists()){Map<String,Object> data=new HashMap<>();data.put("members",ids);data.put("createdAt",FieldValue.serverTimestamp());tx.set(ref,data);}return null;}).addOnSuccessListener(v->openChat(id,targetUid,username)).addOnFailureListener(e->statusView.setText("Не удалось открыть чат: "+friendlyError(e)));}

    private void addChatRow(DocumentSnapshot chat,String otherUid){
        LinearLayout item=row();pad(item,10,12,10,12);item.setBackground(shape(panel,16));
        ImageView avatar=new ImageView(this);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(shape(purple,17));avatar.setClipToOutline(true);
        item.addView(avatar,new LinearLayout.LayoutParams(dp(56),dp(56)));
        LinearLayout details=column();pad(details,13,0,0,0);
        TextView title=text("@Chatly ID",16,0xff222222,true);TextView preview=text(chat.getString("lastMessage")==null?"Начни общение":chat.getString("lastMessage"),14,muted,false);
        details.addView(title);details.addView(preview);item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        db.collection("users").document(otherUid).get().addOnSuccessListener(profile->{if(profile.exists()){String n=profile.getString("username");if(n!=null)title.setText("@"+n);String photo=profile.getString("photoURL");if(photo!=null&&!photo.isEmpty())loadAvatar(avatar,photo);}});
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.bottomMargin=dp(8);body.addView(item,ip);
        item.setOnClickListener(v->openChat(chat.getId(),otherUid,title.getText().toString().replace("@","")));
    }

    private void openChat(String id,String otherUid,String title){
        activeChatId=id;activeName=title;
        if(chatsListener!=null){chatsListener.remove();chatsListener=null;}
        if(messagesListener!=null)messagesListener.remove();
        watchIncomingCalls(id);
        base();header("@"+title,true);
        statusView=text("Загружаем сообщения…",12,muted,false);pad(statusView,12,4,12,4);root.addView(statusView);scroll=new ScrollView(this);body=column();pad(body,14,12,14,12);scroll.addView(body);
        LinearLayout tools=row();pad(tools,10,7,10,7);tools.setBackgroundColor(panel);Button gallery=button("🖼");Button video=button("🎬");Button camera=button("📷");gallery.setTextSize(17);video.setTextSize(17);camera.setTextSize(18);gallery.setBackground(shape(0xff302a49,14));video.setBackground(shape(0xff302a49,14));camera.setBackground(shape(purple,50));LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(46),dp(44));tp.rightMargin=dp(8);tools.addView(gallery,tp);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(dp(46),dp(44));vp.rightMargin=dp(8);tools.addView(video,vp);tools.addView(camera,new LinearLayout.LayoutParams(dp(48),dp(48)));gallery.setOnClickListener(v->pickMedia(false));video.setOnClickListener(v->pickMedia(true));camera.setOnClickListener(v->takePhoto());root.addView(tools,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout options=row();pad(options,10,2,10,2);options.setBackgroundColor(panel);effectSpinner=new Spinner(this);effectSpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Обычный","Голограмма","Свечение","Искры","Неон"}));effectSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){selectedEffect=new String[]{"none","hologram","glow","sparkle","neon"}[p];}});expirySpinner=new Spinner(this);expirySpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Без таймера","1 мин","1 час","24 часа"}));expirySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){selectedExpiry=p==1?60:p==2?3600:p==3?86400:0;}});options.addView(effectSpinner,new LinearLayout.LayoutParams(0,dp(42),1));options.addView(expirySpinner,new LinearLayout.LayoutParams(0,dp(42),1));root.addView(options,new LinearLayout.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout composer=row();pad(composer,10,9,10,9);composer.setBackgroundColor(panel);
        messageInput=new EditText(this);messageInput.setSingleLine(true);messageInput.setHint("Сообщение…");
        messageInput.setTextColor(-1);messageInput.setHintTextColor(muted);messageInput.setBackground(shape(0xfff0f2f5,22));pad(messageInput,14,0,14,0);
        composer.addView(messageInput,new LinearLayout.LayoutParams(0,dp(48),1));
        Button send=button("➤");send.setTextSize(18);LinearLayout.LayoutParams sendp=new LinearLayout.LayoutParams(dp(54),dp(48));sendp.leftMargin=dp(8);
        composer.addView(send,sendp);root.addView(composer,new LinearLayout.LayoutParams(-1,-2));send.setOnClickListener(v->sendMessage());

        Query q=db.collection("chats").document(id).collection("messages");
        messagesListener=q.addSnapshotListener((snap,error)->{
            if(error!=null){statusView.setText("Не удалось загрузить сообщения: "+friendlyError(error));return;}
            if(snap==null)return;body.removeAllViews();statusView.setText(snap.isEmpty()?"Пока нет сообщений":"Сообщений: "+snap.size());
            List<DocumentSnapshot> messages=new ArrayList<>(snap.getDocuments());
            messages.sort((a,b)->{Timestamp ta=a.getTimestamp("createdAt"),tb=b.getTimestamp("createdAt");long x=ta==null?0:ta.toDate().getTime(),y=tb==null?0:tb.toDate().getTime();return Long.compare(x,y);});
            for(DocumentSnapshot m:messages){
                boolean mine=auth.getUid().equals(m.getString("uid"));
                String message=m.getString("text");if(message==null){String mediaUrl=m.getString("imageUrl");if(mediaUrl!=null&&!mediaUrl.isEmpty()){boolean videoMedia=mediaUrl.contains("/video/upload/");LinearLayout mediaLine=row();mediaLine.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);if(videoMedia){TextView media=text("🎬 Видео · открыть",14,Color.WHITE,true);pad(media,14,12,14,12);media.setBackground(shape(mine?0xff0077ff:0xffe5e7eb,18));if(!mine)media.setTextColor(0xff222222);media.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(mediaUrl)));}catch(Exception e){toast("Не удалось открыть видео");}});mediaLine.addView(media,new LinearLayout.LayoutParams(-2,-2));}else{ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);photo.setBackground(shape(mine?0xff30204f:panel,16));photo.setImageDrawable(null);photo.setContentDescription("Фотография в сообщении");LinearLayout.LayoutParams photoParams=new LinearLayout.LayoutParams(dp(240),dp(190));photoParams.bottomMargin=dp(2);mediaLine.addView(photo,photoParams);loadChatPhoto(photo,mediaUrl,false);photo.setOnClickListener(v->showPhotoViewer(mediaUrl));}LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(-1,-2);mlp.bottomMargin=dp(8);body.addView(mediaLine,mlp);}continue;}
                TextView bubble=text(message,15,Color.WHITE,false);pad(bubble,14,10,14,10);if(!mine)bubble.setTextColor(0xff222222);bubble.setBackground(shape(mine?0xff0077ff:0xffe5e7eb,18));
                LinearLayout line=row();line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);line.addView(bubble,new LinearLayout.LayoutParams(-2,-2));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(line,lp);
            }
            scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void loadChatPhoto(ImageView target,String imageUrl,boolean fullSize){
        int maxPixels=fullSize?2200:1000;
        new Thread(()->{
            try{
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                HttpURLConnection first=(HttpURLConnection)new URL(imageUrl).openConnection();
                first.setConnectTimeout(15000);first.setReadTimeout(30000);first.setInstanceFollowRedirects(true);
                InputStream firstStream=first.getInputStream();BitmapFactory.decodeStream(firstStream,null,bounds);firstStream.close();first.disconnect();
                int sample=1;while(bounds.outWidth/sample>maxPixels||bounds.outHeight/sample>maxPixels)sample*=2;
                BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
                HttpURLConnection second=(HttpURLConnection)new URL(imageUrl).openConnection();
                second.setConnectTimeout(15000);second.setReadTimeout(30000);second.setInstanceFollowRedirects(true);
                InputStream secondStream=second.getInputStream();Bitmap bitmap=BitmapFactory.decodeStream(secondStream,null,options);secondStream.close();second.disconnect();
                if(bitmap!=null)runOnUiThread(()->{
                    target.setImageBitmap(bitmap);
                    if(!fullSize){
                        int maxW=getResources().getDisplayMetrics().widthPixels-dp(72);
                        int maxH=dp(320);
                        float scale=Math.min(1f,Math.min((float)maxW/bitmap.getWidth(),(float)maxH/bitmap.getHeight()));
                        target.setLayoutParams(new LinearLayout.LayoutParams(Math.max(dp(100),(int)(bitmap.getWidth()*scale)),Math.max(dp(80),(int)(bitmap.getHeight()*scale))));
                    }
                });
            }catch(Exception e){runOnUiThread(()->{if(!fullSize)target.setImageDrawable(null);});}
        }).start();
    }

    private void showPhotoViewer(String imageUrl){
        ImageView viewer=new ImageView(this);viewer.setBackgroundColor(Color.BLACK);viewer.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int width=getResources().getDisplayMetrics().widthPixels-dp(32);
        int height=getResources().getDisplayMetrics().heightPixels-dp(120);
        AlertDialog dialog=new AlertDialog.Builder(this).setView(viewer).setPositiveButton("Закрыть",null).create();
        dialog.show();
        if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);dialog.getWindow().setLayout(width,height);}
        loadChatPhoto(viewer,imageUrl,true);
    }

    private void pickMedia(boolean video){Intent i=new Intent(Intent.ACTION_GET_CONTENT);i.setType(video?"video/*":"image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(Intent.createChooser(i,video?"Выбрать видео":"Выбрать фотографию"),video?PICK_VIDEO:PICK_IMAGE);}
    private void takePhoto(){try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),CAPTURE_IMAGE);}catch(Exception e){toast("Камера недоступна: "+e.getLocalizedMessage());}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK||data==null)return;try{if(requestCode==PICK_AVATAR){uploadAvatar(data.getData());return;}if(requestCode==CAPTURE_IMAGE){Bitmap bitmap=(Bitmap)data.getExtras().get("data");if(bitmap==null){toast("Камера не вернула фото");return;}File f=File.createTempFile("chatly-camera-",".jpg",getCacheDir());FileOutputStream out=new FileOutputStream(f);bitmap.compress(Bitmap.CompressFormat.JPEG,90,out);out.close();uploadMedia(Uri.fromFile(f),false);}else if(requestCode==PICK_IMAGE)uploadMedia(data.getData(),false);else if(requestCode==PICK_VIDEO)uploadMedia(data.getData(),true);}catch(Exception e){toast("Не удалось обработать файл: "+e.getLocalizedMessage());}}
    private void uploadAvatar(Uri uri){
        if(uri==null||auth.getCurrentUser()==null)return;
        final String uid=auth.getUid();toast("Загружаем аватарку…");
        new Thread(()->{
            HttpURLConnection c=null;
            try{
                String boundary="----ChatlyAvatar"+System.currentTimeMillis();
                c=(HttpURLConnection)new URL("https://api.cloudinary.com/v1_1/how79nbz/image/upload").openConnection();
                c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(20000);c.setReadTimeout(60000);
                c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                DataOutputStream out=new DataOutputStream(c.getOutputStream());
                writePart(out,boundary,"upload_preset","ml_default");
                writePart(out,boundary,"folder","chatly/avatars/"+uid);
                String mime=getContentResolver().getType(uri);if(mime==null)mime="image/jpeg";
                out.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"avatar.jpg\"\r\nContent-Type: "+mime+"\r\n\r\n");
                InputStream in=getContentResolver().openInputStream(uri);byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);in.close();
                out.writeBytes("\r\n--"+boundary+"--\r\n");out.flush();out.close();
                int code=c.getResponseCode();InputStream response=code>=200&&code<300?c.getInputStream():c.getErrorStream();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();while((n=response.read(buf))!=-1)bytes.write(buf,0,n);response.close();
                JSONObject json=new JSONObject(bytes.toString("UTF-8"));
                if(code<200||code>=300)throw new Exception(json.optJSONObject("error")!=null?json.optJSONObject("error").optString("message"):"Cloudinary error "+code);
                String url=json.optString("secure_url");if(url.isEmpty())throw new Exception("Cloudinary не вернул ссылку");
                db.collection("users").document(uid).update("photoURL",url)
                    .addOnSuccessListener(v->{toast("Аватарка обновлена");showProfile();})
                    .addOnFailureListener(e->toast("Фото загружено, но профиль не обновлён: "+friendlyError(e)));
            }catch(Exception e){runOnUiThread(()->toast("Ошибка аватарки: "+friendlyError(e)));}
            finally{if(c!=null)c.disconnect();}
        }).start();
    }

    private void uploadMedia(Uri uri,boolean video){
        if(uri==null||activeChatId==null)return;
        final String chatIdForUpload=activeChatId,uidForUpload=auth.getUid();
        final String effect=selectedEffect;final long expiry=selectedExpiry;
        toast(video?"Загружаем видео…":"Загружаем фото…");
        new Thread(()->{
            HttpURLConnection conn=null;
            try{
                String boundary="----ChatlyBoundary"+System.currentTimeMillis();
                String endpoint="https://api.cloudinary.com/v1_1/how79nbz/"+(video?"video":"image")+"/upload";
                conn=(HttpURLConnection)new URL(endpoint).openConnection();
                conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setConnectTimeout(20000);conn.setReadTimeout(60000);
                conn.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                DataOutputStream out=new DataOutputStream(conn.getOutputStream());
                writePart(out,boundary,"upload_preset","ml_default");
                writePart(out,boundary,"folder","chatly/"+chatIdForUpload+"/"+uidForUpload);
                String mime=getContentResolver().getType(uri);if(mime==null)mime=video?"video/mp4":"image/jpeg";
                out.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"upload."+(video?"mp4":"jpg")+"\"\r\nContent-Type: "+mime+"\r\n\r\n");
                InputStream in=getContentResolver().openInputStream(uri);byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);in.close();
                out.writeBytes("\r\n--"+boundary+"--\r\n");out.flush();out.close();
                int code=conn.getResponseCode();InputStream response=code>=200&&code<300?conn.getInputStream():conn.getErrorStream();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();while((n=response.read(buf))!=-1)bytes.write(buf,0,n);response.close();
                JSONObject json=new JSONObject(bytes.toString("UTF-8"));
                if(code<200||code>=300)throw new Exception(json.optJSONObject("error")!=null?json.optJSONObject("error").optString("message"):"Cloudinary error "+code);
                String url=json.optString("secure_url"),publicId=json.optString("public_id");
                if(url.isEmpty())throw new Exception("Cloudinary не вернул ссылку");
                Map<String,Object> msg=new HashMap<>();msg.put("type","image");msg.put("imageUrl",url);msg.put("imagePath",publicId);
                msg.put("uid",uidForUpload);msg.put("effect",effect);msg.put("expiresAt",expiry>0?new Timestamp(new Date(System.currentTimeMillis()+expiry*1000L)):null);
                msg.put("createdAt",FieldValue.serverTimestamp());
                db.collection("chats").document(chatIdForUpload).collection("messages").add(msg)
                    .addOnSuccessListener(x->{db.collection("chats").document(chatIdForUpload).update("lastMessage",video?"🎬 Видео":"📷 Фото","lastSenderUid",uidForUpload,"lastMessageAt",FieldValue.serverTimestamp());toast(video?"Видео отправлено":"Фото отправлено");})
                    .addOnFailureListener(e->toast("Файл загружен, но сообщение не отправлено: "+friendlyError(e)));
            }catch(Exception e){runOnUiThread(()->toast("Ошибка загрузки: "+friendlyError(e)));}
            finally{if(conn!=null)conn.disconnect();}
        }).start();
    }

    private void writePart(DataOutputStream out,String boundary,String name,String value)throws IOException{out.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"\r\n\r\n"+value+"\r\n");}

    private void sendMessage(){
        if(activeChatId==null||messageInput==null)return;
        String message=messageInput.getText().toString().trim();if(message.isEmpty())return;
        String uid=auth.getUid();messageInput.setEnabled(false);
        Map<String,Object> data=new HashMap<>();data.put("type","text");data.put("text",message);data.put("uid",uid);data.put("effect",selectedEffect);data.put("expiresAt",selectedExpiry>0?new Timestamp(new Date(System.currentTimeMillis()+selectedExpiry*1000L)):null);data.put("createdAt",FieldValue.serverTimestamp());
        String chat=activeChatId;
        db.collection("chats").document(chat).collection("messages").add(data).addOnSuccessListener(ref->{
            messageInput.setText("");messageInput.setEnabled(true);
            Map<String,Object> preview=new HashMap<>();preview.put("lastMessage",message.length()>140?message.substring(0,140):message);preview.put("lastSenderUid",uid);preview.put("lastMessageAt",FieldValue.serverTimestamp());
            db.collection("chats").document(chat).update(preview).addOnFailureListener(e->toast("Сообщение отправлено, но превью не обновилось"));
        }).addOnFailureListener(e->{messageInput.setEnabled(true);toast("Не удалось отправить: "+e.getLocalizedMessage());});
    }

    @Override public void onBackPressed(){if(activeChatId!=null)showChats();else super.onBackPressed();}
    @Override protected void onDestroy(){if(chatsListener!=null)chatsListener.remove();if(messagesListener!=null)messagesListener.remove();if(incomingCallsListener!=null)incomingCallsListener.remove();super.onDestroy();}
}