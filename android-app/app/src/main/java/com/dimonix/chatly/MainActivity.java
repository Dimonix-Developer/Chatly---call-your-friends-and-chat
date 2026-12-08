package com.dimonix.chatly;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.Timestamp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.util.*;

public class MainActivity extends Activity {
    private final int bg=0xff090818,panel=0xff17132f,purple=0xff7838ff,muted=0xffaaa0d0;
    private FirebaseAuth auth; private FirebaseFirestore db;
    private ListenerRegistration chatsListener,messagesListener;
    private LinearLayout root,body,toolbar; private String activeChatId,activeName;
    private EditText emailInput,passwordInput,messageInput; private ScrollView scroll;
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);if(bold)v.setTypeface(null,Typeface.BOLD);return v;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int a,int b,int c,int d){v.setPadding(dp(a),dp(b),dp(c),dp(d));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);FirebaseOptions options=new FirebaseOptions.Builder().setApiKey("AIzaSyD3Er2iVYH6G5vj3YdF6Cj34EJXIXyEiiU").setApplicationId("1:1080401916394:web:a7fb0c1c5807d0744c8293").setProjectId("chatly-19613").setStorageBucket("chatly-19613.firebasestorage.app").build();if(FirebaseApp.getApps(this).isEmpty())FirebaseApp.initializeApp(this,options);auth=FirebaseAuth.getInstance();db=FirebaseFirestore.getInstance();if(auth.getCurrentUser()==null)showLogin();else showChats();}
    private void base(){root=column();root.setBackgroundColor(bg);setContentView(root);}
    private void showLogin(){
        base();LinearLayout wrap=column();pad(wrap,24,24,24,24);wrap.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo=text("◈  Chatly",32,Color.WHITE,true);wrap.addView(logo);
        wrap.addView(text("Твои друзья всегда рядом",15,muted,false));
        TextView note=text("Войди через свой Chatly ID, чтобы открыть переписку и синхронизировать сообщения.",15,Color.WHITE,false);note.setPadding(0,dp(22),0,dp(22));wrap.addView(note);
        emailInput=new EditText(this);emailInput.setSingleLine(true);emailInput.setHint("Email Chatly ID");emailInput.setTextColor(-1);emailInput.setHintTextColor(muted);emailInput.setInputType(33);emailInput.setBackground(shape(panel,14));pad(emailInput,15,0,15,0);LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,dp(54));ep.bottomMargin=dp(12);wrap.addView(emailInput,ep);
        passwordInput=new EditText(this);passwordInput.setSingleLine(true);passwordInput.setHint("Пароль");passwordInput.setTextColor(-1);passwordInput.setHintTextColor(muted);passwordInput.setInputType(129);passwordInput.setBackground(shape(panel,14));pad(passwordInput,15,0,15,0);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(54));pp.bottomMargin=dp(16);wrap.addView(passwordInput,pp);
        Button login=new Button(this);login.setText("Войти в Chatly");login.setTextColor(-1);login.setBackground(shape(purple,16));wrap.addView(login,new LinearLayout.LayoutParams(-1,dp(52)));
        TextView hint=text("Используй email и пароль своего аккаунта Chatly ID. Данные проверяются Firebase Auth.",12,muted,false);hint.setPadding(0,dp(15),0,0);wrap.addView(hint);
        root.addView(wrap,new LinearLayout.LayoutParams(-1,-1));
        login.setOnClickListener(v->{String e=emailInput.getText().toString().trim(),p=passwordInput.getText().toString();if(e.isEmpty()||p.isEmpty()){toast("Введи email и пароль Chatly ID");return;}login.setEnabled(false);auth.signInWithEmailAndPassword(e,p).addOnCompleteListener(task->{login.setEnabled(true);if(task.isSuccessful())showChats();else toast("Не удалось войти: "+(task.getException()!=null?task.getException().getLocalizedMessage():"проверь данные"));});});
    }
    private void header(String title,boolean back){
        toolbar=row();pad(toolbar,16,8,16,8);toolbar.setBackgroundColor(panel);
        if(back){TextView b=text("‹",32,-1,true);b.setGravity(Gravity.CENTER);toolbar.addView(b,new LinearLayout.LayoutParams(dp(42),dp(48)));b.setOnClickListener(v->showChats());}
        TextView name=text(title,20,-1,true);toolbar.addView(name,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView profile=text("⋯",24,muted,true);profile.setGravity(Gravity.CENTER);toolbar.addView(profile,new LinearLayout.LayoutParams(dp(38),dp(48)));profile.setOnClickListener(v->{auth.signOut();showLogin();});
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
    }
    private void showChats(){
        if(chatsListener!=null){chatsListener.remove();chatsListener=null;}if(messagesListener!=null){messagesListener.remove();messagesListener=null;}activeChatId=null;
        base();header("Chatly",false);
        TextView sub=text("Твои сообщения синхронизируются с Chatly",13,muted,false);pad(sub,18,12,18,12);root.addView(sub);
        scroll=new ScrollView(this);body=column();pad(body,16,4,16,16);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FirebaseUser user=auth.getCurrentUser();if(user==null){showLogin();return;}
        chatsListener=db.collection("chats").whereArrayContains("members",user.getUid()).addSnapshotListener((snap,error)->{
            if(error!=null){toast("Ошибка загрузки чатов: "+error.getLocalizedMessage());return;}if(snap==null)return;
            body.removeAllViews();if(snap.isEmpty()){TextView empty=text("Пока нет чатов. Открой Chatly и начни переписку — она появится здесь.",15,muted,false);pad(empty,8,20,8,20);body.addView(empty);return;}
            List<DocumentSnapshot> docs=new ArrayList<>(snap.getDocuments());docs.sort((a,b)->{Timestamp ta=a.getTimestamp("lastMessageAt"),tb=b.getTimestamp("lastMessageAt");long x=ta==null?0:ta.toDate().getTime(),y=tb==null?0:tb.toDate().getTime();return Long.compare(y,x);});
            for(DocumentSnapshot d:docs){List<String> members=(List<String>)d.get("members");if(members==null)continue;String other=null;for(String uid:members)if(!uid.equals(user.getUid())){other=uid;break;}if(other==null)continue;addChatRow(d,other);}
        });
    }
    private void addChatRow(DocumentSnapshot chat,String otherUid){
        LinearLayout item=row();pad(item,0,11,0,11);TextView avatar=text("◈",22,-1,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(shape(purple,17));item.addView(avatar,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout details=column();pad(details,13,0,0,0);String last=chat.getString("lastMessage");details.addView(text("Chatly ID",16,-1,true));details.addView(text(last==null?"Начни общение":last,13,muted,false));item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        db.collection("users").document(otherUid).get().addOnSuccessListener(profile->{if(profile.exists()){String n=profile.getString("username");if(n!=null)((TextView)details.getChildAt(0)).setText(n);}});
        body.addView(item);View line=new View(this);line.setBackgroundColor(0xff282342);body.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        item.setOnClickListener(v->{List<String> members=(List<String>)chat.get("members");String other="Chatly ID";if(members!=null){for(String member:members){if(!member.equals(auth.getUid())){other=member;break;}}}openChat(chat.getId(),other);});
    }
    private void openChat(String id,String other){
        activeChatId=id;activeName=other;if(chatsListener!=null){chatsListener.remove();chatsListener=null;}if(messagesListener!=null)messagesListener.remove();
        base();header("Переписка",true);scroll=new ScrollView(this);body=column();pad(body,14,12,14,12);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout composer=row();pad(composer,10,9,10,9);composer.setBackgroundColor(panel);messageInput=new EditText(this);messageInput.setSingleLine(true);messageInput.setHint("Напишите сообщение…");messageInput.setTextColor(-1);messageInput.setHintTextColor(muted);messageInput.setBackground(shape(0xff292342,18));pad(messageInput,14,0,14,0);composer.addView(messageInput,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView send=text("➤",20,-1,true);send.setGravity(Gravity.CENTER);send.setBackground(shape(purple,16));LinearLayout.LayoutParams sendp=new LinearLayout.LayoutParams(dp(50),dp(48));sendp.leftMargin=dp(8);composer.addView(send,sendp);root.addView(composer,new LinearLayout.LayoutParams(-1,-2));send.setOnClickListener(v->sendMessage());
        Query q=db.collection("chats").document(id).collection("messages").orderBy("createdAt",Query.Direction.ASCENDING);
        messagesListener=q.addSnapshotListener((snap,error)->{if(error!=null){toast("Не удалось загрузить сообщения");return;}if(snap==null)return;body.removeAllViews();for(DocumentSnapshot m:snap.getDocuments()){String message=m.getString("text");if(message==null)continue;boolean mine=auth.getUid().equals(m.getString("uid"));TextView bubble=text(message,15,Color.WHITE,false);pad(bubble,14,10,14,10);bubble.setBackground(shape(mine?0xff6130c9:panel,18));LinearLayout line=row();line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);line.addView(bubble,bp);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(line,lp);}scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
    }
    private void sendMessage(){
        if(activeChatId==null||messageInput==null)return;String message=messageInput.getText().toString().trim();if(message.isEmpty())return;String uid=auth.getUid();messageInput.setEnabled(false);
        Map<String,Object> data=new HashMap<>();data.put("type","text");data.put("text",message);data.put("uid",uid);data.put("effect","none");data.put("expiresAt",null);data.put("createdAt",FieldValue.serverTimestamp());
        String chat=activeChatId;
        db.collection("chats").document(chat).collection("messages").add(data).addOnSuccessListener(ref->{
            messageInput.setText("");messageInput.setEnabled(true);
            Map<String,Object> preview=new HashMap<>();preview.put("lastMessage",message.length()>140?message.substring(0,140):message);preview.put("lastSenderUid",uid);preview.put("lastMessageAt",FieldValue.serverTimestamp());
            db.collection("chats").document(chat).update(preview).addOnFailureListener(e->toast("Сообщение отправлено, но превью не обновилось"));
        }).addOnFailureListener(e->{messageInput.setEnabled(true);toast("Не удалось отправить: "+e.getLocalizedMessage());});
    }
    @Override public void onBackPressed(){if(activeChatId!=null)showChats();else super.onBackPressed();}
    @Override protected void onDestroy(){if(chatsListener!=null)chatsListener.remove();if(messagesListener!=null)messagesListener.remove();super.onDestroy();}
}