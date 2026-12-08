package com.dimonix.chatly;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.Toast;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import org.webrtc.*;

import java.util.*;

public class CallActivity extends Activity {
    private static final int PERMISSIONS = 731;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private String callId, chatId, remoteUid, remoteName, mediaType;
    private boolean outgoing, muted=false, cameraEnabled=true, finishingCall=false;
    private PeerConnectionFactory factory;
    private PeerConnection peer;
    private EglBase egl;
    private SurfaceViewRenderer localView, remoteView;
    private VideoTrack localVideoTrack;
    private AudioTrack localAudioTrack;
    private VideoCapturer capturer;
    private VideoSource videoSource;
    private AudioSource audioSource;
    private org.webrtc.MediaStream localStream;
    private ListenerRegistration callListener, candidateListener;
    private final List<IceCandidate> pendingCandidates = new ArrayList<>();
    private final List<IceCandidate> pendingLocalCandidates = new ArrayList<>();
    private TextView status, title;
    private Button muteButton, cameraButton, hangupButton, answerButton, rejectButton, messagesButton;
    private boolean initialized=false, controlsVisible=true;
    private LinearLayout callControls;
    private FrameLayout callVideoFrame;


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(12,18,32));
        getWindow().setNavigationBarColor(Color.BLACK);
        callId=getIntent().getStringExtra("callId");
        chatId=getIntent().getStringExtra("chatId");
        remoteUid=getIntent().getStringExtra("remoteUid");
        remoteName=getIntent().getStringExtra("remoteName");
        mediaType=getIntent().getStringExtra("mediaType");
        if(mediaType==null)mediaType="audio";
        outgoing=getIntent().getBooleanExtra("outgoing",true);
        if(FirebaseApp.getApps(this).isEmpty())FirebaseApp.initializeApp(this);
        auth=FirebaseAuth.getInstance(); db=FirebaseFirestore.getInstance();
        buildUi();
        if(auth.getCurrentUser()==null){finish();return;}
        if(!hasPermissions()){requestPermissions(requiredPermissions(),PERMISSIONS);return;}
        startCallFlow();
    }

    private String[] requiredPermissions(){
        return mediaType.equals("video")
            ? new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.CAMERA}
            : new String[]{Manifest.permission.RECORD_AUDIO};
    }
    private boolean hasPermissions(){
        for(String p:requiredPermissions())if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;
        return true;
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==PERMISSIONS){
            if(hasPermissions())startCallFlow();
            else {toast("Для звонка нужно разрешить доступ к микрофону"+(mediaType.equals("video")?" и камере":"")+".");finish();}
        }
    }

    private void buildUi(){
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(24),dp(18),dp(18));
        root.setBackgroundColor(0xff080d19);
        setContentView(root);
        TextView topLabel=new TextView(this);
        topLabel.setText("CHATLY  •  ЗВОНОК");topLabel.setTextColor(0xff7f91ad);topLabel.setTextSize(11);topLabel.setLetterSpacing(0.16f);topLabel.setGravity(Gravity.CENTER);
        root.addView(topLabel,new LinearLayout.LayoutParams(-1,dp(28)));
        title=new TextView(this);title.setText(mediaType.equals("video")?"Видеозвонок":"Аудиозвонок");title.setTextColor(Color.WHITE);title.setTextSize(23);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,dp(42));tp.topMargin=dp(4);root.addView(title,tp);
        status=new TextView(this);status.setText(outgoing?"Вызов собеседника…":"Входящий звонок");status.setTextColor(0xffcbd5e1);status.setTextSize(14);status.setGravity(Gravity.CENTER);status.setBackground(roundDrawable(0xff172238,24));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,dp(36));sp.gravity=Gravity.CENTER;sp.topMargin=dp(8);sp.bottomMargin=dp(14);root.addView(status,sp);
        FrameLayout videoFrame=new FrameLayout(this);callVideoFrame=videoFrame;videoFrame.setBackground(roundDrawable(0xff111c30,26));videoFrame.setClipToOutline(true);
        LinearLayout.LayoutParams vf=new LinearLayout.LayoutParams(-1,0,1);vf.topMargin=dp(4);vf.bottomMargin=dp(18);root.addView(videoFrame,vf);
        egl=EglBase.create();remoteView=new SurfaceViewRenderer(this);remoteView.init(egl.getEglBaseContext(),null);remoteView.setEnableHardwareScaler(true);remoteView.setMirror(false);videoFrame.addView(remoteView,new FrameLayout.LayoutParams(-1,-1));
        TextView audioAvatar=new TextView(this);String initials=(remoteName==null||remoteName.trim().isEmpty())?"C":remoteName.trim().substring(0,1).toUpperCase(Locale.ROOT);audioAvatar.setText(initials);audioAvatar.setTextColor(Color.WHITE);audioAvatar.setTextSize(42);audioAvatar.setTypeface(null,Typeface.BOLD);audioAvatar.setGravity(Gravity.CENTER);audioAvatar.setBackground(roundDrawable(0xff2456a6,100));
        videoFrame.addView(audioAvatar,new FrameLayout.LayoutParams(dp(132),dp(132),Gravity.CENTER));
        TextView remoteCaption=new TextView(this);remoteCaption.setText(remoteName==null?"Собеседник":"@"+remoteName);remoteCaption.setTextColor(Color.WHITE);remoteCaption.setTextSize(17);remoteCaption.setTypeface(null,Typeface.BOLD);remoteCaption.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams captionParams=new FrameLayout.LayoutParams(-1,dp(44),Gravity.BOTTOM);captionParams.bottomMargin=dp(16);videoFrame.addView(remoteCaption,captionParams);
        localView=new SurfaceViewRenderer(this);localView.init(egl.getEglBaseContext(),null);localView.setEnableHardwareScaler(true);localView.setMirror(true);
        FrameLayout.LayoutParams localParams=new FrameLayout.LayoutParams(dp(112),dp(154),Gravity.RIGHT|Gravity.TOP);localParams.setMargins(0,dp(12),dp(12),0);videoFrame.addView(localView,localParams);
        if(!mediaType.equals("video")){localView.setVisibility(View.GONE);remoteView.setVisibility(View.GONE);}else{audioAvatar.setVisibility(View.GONE);remoteCaption.setVisibility(View.GONE);}
        LinearLayout controls=new LinearLayout(this);callControls=controls;controls.setGravity(Gravity.CENTER);controls.setOrientation(LinearLayout.HORIZONTAL);root.addView(controls,new LinearLayout.LayoutParams(-1,dp(82)));
        muteButton=controlButton("Выключить микрофон",0xff26364f);cameraButton=controlButton("Выключить камеру",0xff26364f);hangupButton=controlButton("Сбросить",0xffe5484d);answerButton=controlButton("Ответить",0xff16845b);rejectButton=controlButton("Отклонить",0xffe5484d);
        // Keep every control attached to the row. Incoming calls switch visibility after acceptance.
        controls.addView(muteButton);
        controls.addView(cameraButton);
        controls.addView(hangupButton);
        controls.addView(rejectButton);
        controls.addView(answerButton);
        if (!outgoing) {
            muteButton.setVisibility(View.GONE);
            cameraButton.setVisibility(View.GONE);
            hangupButton.setVisibility(View.GONE);
            rejectButton.setVisibility(View.VISIBLE);
            answerButton.setVisibility(View.VISIBLE);
        } else {
            rejectButton.setVisibility(View.GONE);
            answerButton.setVisibility(View.GONE);
            cameraButton.setVisibility(mediaType.equals("video") ? View.VISIBLE : View.GONE);
        }
        muteButton.setOnClickListener(v->{muted=!muted;if(localAudioTrack!=null)localAudioTrack.setEnabled(!muted);muteButton.setText(muted?"Включить микрофон":"Выключить микрофон");});
        cameraButton.setOnClickListener(v->{cameraEnabled=!cameraEnabled;if(localVideoTrack!=null)localVideoTrack.setEnabled(cameraEnabled);cameraButton.setText(cameraEnabled?"Выключить камеру":"Включить камеру");});
        messagesButton=controlButton("💬 Сообщения",0xff26364f);messagesButton.setVisibility(View.GONE);LinearLayout.LayoutParams messagesParams=new LinearLayout.LayoutParams(-1,dp(48));messagesParams.topMargin=dp(4);root.addView(messagesButton,messagesParams);messagesButton.setOnClickListener(v->openMessages());
        hangupButton.setOnClickListener(v->hangup("ended"));answerButton.setOnClickListener(v->{answerButton.setEnabled(false);answerIncoming();});rejectButton.setOnClickListener(v->hangup("rejected"));
        root.setOnClickListener(v -> toggleCallControls());
        videoFrame.setOnClickListener(v -> toggleCallControls());
        audioAvatar.setOnClickListener(v -> toggleCallControls());
        remoteCaption.setOnClickListener(v -> toggleCallControls());
        localView.setOnClickListener(v -> toggleCallControls());
        remoteView.setOnClickListener(v -> toggleCallControls());
    }
    private android.graphics.drawable.GradientDrawable roundDrawable(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private Button controlButton(String label,int color){Button b=new Button(this);b.setText(label);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setTypeface(null,Typeface.BOLD);b.setAllCaps(false);b.setMinWidth(0);b.setPadding(dp(10),0,dp(10),0);b.setBackground(roundDrawable(color,28));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(58),1);p.setMargins(dp(4),dp(4),dp(4),dp(4));b.setLayoutParams(p);return b;}
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    private void startCallFlow(){
        if(initialized||isFinishing())return;initialized=true;
        try{
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions());
            DefaultVideoEncoderFactory enc=new DefaultVideoEncoderFactory(egl.getEglBaseContext(),true,true);
            DefaultVideoDecoderFactory dec=new DefaultVideoDecoderFactory(egl.getEglBaseContext());
            factory=PeerConnectionFactory.builder().setVideoEncoderFactory(enc).setVideoDecoderFactory(dec).createPeerConnectionFactory();
            createMedia();
            createPeer();
            if(outgoing)createOutgoingCall();else loadIncomingCall();
        }catch(Exception e){fail("Не удалось подготовить звонок: "+e.getMessage());}
    }

    private void createMedia(){
        audioSource=factory.createAudioSource(new MediaConstraints());
        localAudioTrack=factory.createAudioTrack("chatly_audio",audioSource);
        localStream=factory.createLocalMediaStream("chatly_stream");localStream.addTrack(localAudioTrack);
        if(mediaType.equals("video")){
            Camera2Enumerator enumerator=new Camera2Enumerator(this);
            String[] names=enumerator.getDeviceNames();String cameraName=null;
            for(String n:names)if(enumerator.isFrontFacing(n)){cameraName=n;break;}
            if(cameraName==null&&names.length>0)cameraName=names[0];
            if(cameraName==null)throw new IllegalStateException("Камера не найдена");
            capturer=enumerator.createCapturer(cameraName,null);
            videoSource=factory.createVideoSource(false);
            SurfaceTextureHelper helper=SurfaceTextureHelper.create("ChatlyCamera",egl.getEglBaseContext());
            capturer.initialize(helper,this,videoSource.getCapturerObserver());
            capturer.startCapture(640,480,24);
            localVideoTrack=factory.createVideoTrack("chatly_video",videoSource);
            localVideoTrack.addSink(localView);localStream.addTrack(localVideoTrack);
            localView.setVisibility(View.VISIBLE);remoteView.setVisibility(View.VISIBLE);
        }
    }

    private void createPeer(){
        List<PeerConnection.IceServer> ice=new ArrayList<>();
        ice.add(PeerConnection.IceServer.builder("stun:stun.relay.metered.ca:80").createIceServer());
        ice.add(PeerConnection.IceServer.builder("turn:global.relay.metered.ca:80").setUsername("fc77bcf1ed43545244f3e544").setPassword("cx8iDmfVKowmYVa4").createIceServer());
        ice.add(PeerConnection.IceServer.builder("turn:global.relay.metered.ca:80?transport=tcp").setUsername("fc77bcf1ed43545244f3e544").setPassword("cx8iDmfVKowmYVa4").createIceServer());
        ice.add(PeerConnection.IceServer.builder("turn:global.relay.metered.ca:443").setUsername("fc77bcf1ed43545244f3e544").setPassword("cx8iDmfVKowmYVa4").createIceServer());
        ice.add(PeerConnection.IceServer.builder("turns:global.relay.metered.ca:443?transport=tcp").setUsername("fc77bcf1ed43545244f3e544").setPassword("cx8iDmfVKowmYVa4").createIceServer());
        PeerConnection.RTCConfiguration config=new PeerConnection.RTCConfiguration(ice);config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;config.iceCandidatePoolSize=10;
        peer=factory.createPeerConnection(config,new PeerConnection.Observer(){
            public void onSignalingChange(PeerConnection.SignalingState s){}
            public void onIceConnectionChange(PeerConnection.IceConnectionState s){runOnUiThread(()->status.setText("Соединение: "+s.toString()));}
            public void onStandardizedIceConnectionChange(PeerConnection.IceConnectionState s){}
            public void onConnectionChange(PeerConnection.PeerConnectionState s){runOnUiThread(()->{status.setText(s==PeerConnection.PeerConnectionState.CONNECTED?"Звонок подключён":"Состояние: "+s);});}
            public void onIceConnectionReceivingChange(boolean b){}
            public void onIceGatheringChange(PeerConnection.IceGatheringState s){}
            public void onIceCandidate(IceCandidate c){publishCandidate(c);}
            public void onIceCandidatesRemoved(IceCandidate[] c){}
            public void onAddStream(org.webrtc.MediaStream s){if(s.videoTracks.size()>0)s.videoTracks.get(0).addSink(remoteView);}
            public void onRemoveStream(org.webrtc.MediaStream s){}
            public void onDataChannel(DataChannel c){}
            public void onRenegotiationNeeded(){}
            public void onAddTrack(RtpReceiver receiver,org.webrtc.MediaStream[] streams){if(receiver.track() instanceof VideoTrack){VideoTrack v=(VideoTrack)receiver.track();v.addSink(remoteView);}}
            public void onTrack(RtpTransceiver transceiver){}
        });
        if(peer==null)throw new IllegalStateException("WebRTC не создал соединение");
        peer.addTrack(localAudioTrack,Collections.singletonList("chatly_stream"));
        if(localVideoTrack!=null)peer.addTrack(localVideoTrack,Collections.singletonList("chatly_stream"));
    }

    private void createOutgoingCall(){
        peer.createOffer(new SimpleSdp(){
            public void onCreateSuccess(SessionDescription offer){
                peer.setLocalDescription(new SimpleSdp(){public void onSetSuccess(){
                    Map<String,Object> data=new HashMap<>();data.put("callerUid",auth.getUid());data.put("calleeUid",remoteUid);data.put("chatId",chatId);data.put("mediaType",mediaType);data.put("status","ringing");data.put("offer",sdpMap(offer));data.put("createdAt",FieldValue.serverTimestamp());
                    db.collection("calls").add(data).addOnSuccessListener(ref->{callId=ref.getId();messagesButton.setVisibility(View.VISIBLE);startOngoingCallService();for(IceCandidate candidate:new ArrayList<>(pendingLocalCandidates))publishCandidate(candidate);pendingLocalCandidates.clear();watchCall();watchCandidates(remoteUid);status.setText("Ожидаем ответа…");}).addOnFailureListener(e->fail("Не удалось создать звонок: "+e.getMessage()));
                }public void onSetFailure(String e){fail(e);}},offer);
            }
            public void onCreateFailure(String e){fail(e);}
        },new MediaConstraints());
    }

    private void loadIncomingCall(){
        if(callId==null){fail("Не найден входящий звонок");return;}
        db.collection("calls").document(callId).get().addOnSuccessListener(doc->{
            if(!doc.exists()){fail("Звонок уже недоступен");return;}
            Map<String,Object> data=doc.getData();
            if(!"ringing".equals(data.get("status"))||!auth.getUid().equals(data.get("calleeUid"))){fail("Звонок уже завершён");return;}
            remoteUid=(String)data.get("callerUid");chatId=(String)data.get("chatId");
            mediaType=(String)data.getOrDefault("mediaType","audio");
            title.setText((mediaType.equals("video")?"Видеозвонок":"Аудиозвонок")+" · "+(remoteName==null?"Chatly":remoteName));
            status.setText("Входящий звонок");
        }).addOnFailureListener(e->fail(e.getMessage()));
    }

    private void answerIncoming(){
        db.collection("calls").document(callId).get().addOnSuccessListener(doc->{
            if(!doc.exists()){fail("Звонок уже завершён");return;}
            Map<String,Object> data=doc.getData();
            Object raw=data.get("offer");if(!(raw instanceof Map)){fail("Нет данных звонка");return;}
            Map<String,Object> offer=(Map<String,Object>)raw;
            SessionDescription remote=new SessionDescription(SessionDescription.Type.OFFER,(String)offer.get("sdp"));
            peer.setRemoteDescription(new SimpleSdp(){public void onSetSuccess(){flushCandidates();peer.createAnswer(new SimpleSdp(){public void onCreateSuccess(SessionDescription answer){peer.setLocalDescription(new SimpleSdp(){public void onSetSuccess(){
                Map<String,Object> update=new HashMap<>();update.put("answer",sdpMap(answer));update.put("status","accepted");
                db.collection("calls").document(callId).update(update).addOnSuccessListener(v->runOnUiThread(()->{
                    answerButton.setVisibility(View.GONE);
                    rejectButton.setVisibility(View.GONE);
                    muteButton.setVisibility(View.VISIBLE);
                    cameraButton.setVisibility(mediaType.equals("video") ? View.VISIBLE : View.GONE);
                    hangupButton.setVisibility(View.VISIBLE);
                    messagesButton.setVisibility(View.VISIBLE);
                    startOngoingCallService();
                    watchCall();
                    watchCandidates(remoteUid);
                    status.setText("Подключаемся…");
                })).addOnFailureListener(e->fail(e.getMessage()));
            }public void onSetFailure(String e){fail(e);}},answer);}public void onCreateFailure(String e){fail(e);}},new MediaConstraints());}public void onSetFailure(String e){fail(e);}},remote);
            watchCandidates(remoteUid);
        }).addOnFailureListener(e->fail(e.getMessage()));
    }

    private Map<String,Object> sdpMap(SessionDescription s){Map<String,Object> m=new HashMap<>();m.put("type",s.type.canonicalForm());m.put("sdp",s.description);return m;}
    private void watchCall(){
        if(callListener!=null)callListener.remove();
        callListener=db.collection("calls").document(callId).addSnapshotListener((snap,error)->{
            if(error!=null||snap==null||!snap.exists())return;Map<String,Object> d=snap.getData();
            String state=(String)d.get("status");
            if(outgoing&&d.get("answer") instanceof Map&&peer!=null&&peer.getRemoteDescription()==null){
                Map<String,Object> a=(Map<String,Object>)d.get("answer");
                SessionDescription answer=new SessionDescription(SessionDescription.Type.ANSWER,(String)a.get("sdp"));
                peer.setRemoteDescription(new SimpleSdp(){public void onSetSuccess(){flushCandidates();status.setText("Соединение устанавливается…");}public void onSetFailure(String e){fail(e);}},answer);
            }
            if("ended".equals(state)||"rejected".equals(state)||"missed".equals(state)){status.setText("Звонок завершён");new android.os.Handler().postDelayed(()->finish(),700);}
        });
    }
    private void watchCandidates(String uid){
        if(candidateListener!=null)candidateListener.remove();
        candidateListener=db.collection("calls").document(callId).collection("candidates").whereEqualTo("senderUid",uid).addSnapshotListener((snap,error)->{
            if(error!=null||snap==null||peer==null)return;
            for(DocumentChange change:snap.getDocumentChanges())if(change.getType()==DocumentChange.Type.ADDED){
                Map<String,Object> c=change.getDocument().getData();Object raw=c.get("candidate");
                if(raw instanceof Map){Map<String,Object> m=(Map<String,Object>)raw;IceCandidate candidate=new IceCandidate((String)m.get("sdpMid"),((Number)m.get("sdpMLineIndex")).intValue(),(String)m.get("candidate"));if(peer.getRemoteDescription()!=null)peer.addIceCandidate(candidate);else pendingCandidates.add(candidate);}
            }
        });
    }
    private void flushCandidates(){if(peer==null||peer.getRemoteDescription()==null)return;for(IceCandidate c:new ArrayList<>(pendingCandidates))peer.addIceCandidate(c);pendingCandidates.clear();}
    private void publishCandidate(IceCandidate c){
        if(callId==null){pendingLocalCandidates.add(c);return;}
        if(auth.getCurrentUser()==null)return;
        Map<String,Object> data=new HashMap<>();data.put("senderUid",auth.getUid());
        Map<String,Object> candidate=new HashMap<>();candidate.put("sdpMid",c.sdpMid);candidate.put("sdpMLineIndex",c.sdpMLineIndex);candidate.put("candidate",c.sdp);data.put("candidate",candidate);data.put("createdAt",FieldValue.serverTimestamp());
        db.collection("calls").document(callId).collection("candidates").add(data);
    }
    private void openMessages(){
        if(chatId==null||chatId.isEmpty()){
            toast("Не удалось открыть переписку: ID чата отсутствует.");
            return;
        }
        Intent intent=new Intent(this,MainActivity.class);
        intent.putExtra("openChatId",chatId);
        startActivity(intent);
    }

    private void toggleCallControls(){
        if(callControls==null)return;
        controlsVisible=!controlsVisible;
        callControls.setVisibility(controlsVisible?View.VISIBLE:View.GONE);
        if(status!=null)status.setVisibility(controlsVisible?View.VISIBLE:View.GONE);
    }
    private void startOngoingCallService(){
        if(callId==null)return;
        Intent intent=new Intent(this,CallOngoingService.class);
        intent.setAction(CallOngoingService.ACTION_START);
        intent.putExtra("callId",callId);
        intent.putExtra("chatId",chatId);
        intent.putExtra("remoteUid",remoteUid);
        intent.putExtra("remoteName",remoteName);
        intent.putExtra("mediaType",mediaType);
        intent.putExtra("outgoing",outgoing);
        try {
            if(android.os.Build.VERSION.SDK_INT>=26) startForegroundService(intent);
            else startService(intent);
        } catch (RuntimeException serviceError) {
            android.util.Log.w("ChatlyCall", "Could not start call notification service; keeping the call active", serviceError);
        }
    }
    private void stopOngoingCallService(){
        try{stopService(new Intent(this,CallOngoingService.class));}catch(Exception ignored){}
    }
    private void hangup(String state){
        if(finishingCall)return;finishingCall=true;
        if(callId!=null)db.collection("calls").document(callId).update("status",state).addOnCompleteListener(t->cleanupAndFinish());
        else cleanupAndFinish();
    }
    private void cleanupAndFinish(){
        stopOngoingCallService();
        if(finishingCall && isFinishing())return;
        finishingCall=true;
        if(callListener!=null)callListener.remove();if(candidateListener!=null)candidateListener.remove();
        try{if(capturer!=null)capturer.stopCapture();}catch(Exception ignored){}
        if(capturer!=null){capturer.dispose();capturer=null;}
        if(peer!=null){peer.close();peer.dispose();peer=null;}
        if(localView!=null){localView.release();localView=null;}if(remoteView!=null){remoteView.release();remoteView=null;}
        if(factory!=null){factory.dispose();factory=null;}if(egl!=null){egl.release();egl=null;}
        finish();
    }
    private void fail(String message){runOnUiThread(()->{status.setText("Ошибка: "+message);new AlertDialog.Builder(this).setTitle("Chatly").setMessage(message).setPositiveButton("Закрыть",(d,w)->cleanupAndFinish()).setOnCancelListener(d->cleanupAndFinish()).show();});}
    @Override public void onBackPressed(){hangup("ended");}
    @Override protected void onDestroy(){if(!finishingCall)cleanupAndFinish();super.onDestroy();}

    private abstract static class SimpleSdp implements SdpObserver {
        public void onCreateSuccess(SessionDescription s){} public void onSetSuccess(){}
        public void onCreateFailure(String e){} public void onSetFailure(String e){}
    }
}
