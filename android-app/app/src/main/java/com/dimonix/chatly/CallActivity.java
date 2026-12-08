package com.dimonix.chatly;

import android.Manifest;
import android.app.Activity;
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
    private Button muteButton, cameraButton, hangupButton, answerButton, rejectButton;
    private boolean initialized=false;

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
        FirebaseOptions opts=new FirebaseOptions.Builder()
            .setApiKey("AIzaSyD3Er2iVYH6G5vj3YdF6Cj34EJXIXyEiiU")
            .setApplicationId("1:1080401916394:web:a7fb0c1c5807d0744c8293")
            .setProjectId("chatly-19613")
            .setStorageBucket("chatly-19613.firebasestorage.app").build();
        if(FirebaseApp.getApps(this).isEmpty())FirebaseApp.initializeApp(this,opts);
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
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(18,28,18,18);root.setBackgroundColor(Color.rgb(12,18,32));setContentView(root);
        title=new TextView(this);title.setText((mediaType.equals("video")?"Видеозвонок":"Аудиозвонок")+" · "+(remoteName==null?"Chatly":remoteName));title.setTextColor(Color.WHITE);title.setTextSize(21);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);root.addView(title,new LinearLayout.LayoutParams(-1,58));
        status=new TextView(this);status.setText(outgoing?"Вызываем собеседника…":"Входящий звонок");status.setTextColor(0xffcbd5e1);status.setTextSize(15);status.setGravity(Gravity.CENTER);root.addView(status,new LinearLayout.LayoutParams(-1,42));
        FrameLayout videoFrame=new FrameLayout(this);videoFrame.setBackgroundColor(Color.BLACK);LinearLayout.LayoutParams vf=new LinearLayout.LayoutParams(-1,0,1);vf.topMargin=12;vf.bottomMargin=16;root.addView(videoFrame,vf);
        egl=EglBase.create();
        remoteView=new SurfaceViewRenderer(this);remoteView.init(egl.getEglBaseContext(),null);remoteView.setEnableHardwareScaler(true);remoteView.setMirror(false);videoFrame.addView(remoteView,new FrameLayout.LayoutParams(-1,-1));
        localView=new SurfaceViewRenderer(this);localView.init(egl.getEglBaseContext(),null);localView.setEnableHardwareScaler(true);localView.setMirror(true);
        FrameLayout.LayoutParams localParams=new FrameLayout.LayoutParams(dp(112),dp(156),Gravity.RIGHT|Gravity.TOP);localParams.setMargins(0,12,12,0);videoFrame.addView(localView,localParams);
        if(!mediaType.equals("video")){localView.setVisibility(View.GONE);remoteView.setVisibility(View.GONE);}
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);controls.setOrientation(LinearLayout.HORIZONTAL);root.addView(controls,new LinearLayout.LayoutParams(-1,72));
        muteButton=controlButton("Микрофон");cameraButton=controlButton("Камера");hangupButton=controlButton("Завершить");answerButton=controlButton("Ответить");rejectButton=controlButton("Отклонить");
        controls.addView(muteButton);if(mediaType.equals("video"))controls.addView(cameraButton);controls.addView(hangupButton);
        if(!outgoing){answerButton.setVisibility(View.VISIBLE);rejectButton.setVisibility(View.VISIBLE);controls.addView(answerButton);controls.addView(rejectButton);muteButton.setVisibility(View.GONE);cameraButton.setVisibility(View.GONE);hangupButton.setVisibility(View.GONE);}
        muteButton.setOnClickListener(v->{muted=!muted;if(localAudioTrack!=null)localAudioTrack.setEnabled(!muted);muteButton.setText(muted?"Включить звук":"Микрофон");});
        cameraButton.setOnClickListener(v->{cameraEnabled=!cameraEnabled;if(localVideoTrack!=null)localVideoTrack.setEnabled(cameraEnabled);cameraButton.setText(cameraEnabled?"Камера выкл.":"Включить камеру");});
        hangupButton.setOnClickListener(v->hangup("ended"));
        answerButton.setOnClickListener(v->{answerButton.setEnabled(false);answerIncoming();});
        rejectButton.setOnClickListener(v->hangup("rejected"));
    }
    private Button controlButton(String label){Button b=new Button(this);b.setText(label);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setBackgroundColor(0xff26344d);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,56);p.setMargins(4,4,4,4);b.setLayoutParams(p);return b;}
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
                    db.collection("calls").add(data).addOnSuccessListener(ref->{callId=ref.getId();for(IceCandidate candidate:new ArrayList<>(pendingLocalCandidates))publishCandidate(candidate);pendingLocalCandidates.clear();watchCall();watchCandidates(remoteUid);status.setText("Ожидаем ответа…");}).addOnFailureListener(e->fail("Не удалось создать звонок: "+e.getMessage()));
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
                db.collection("calls").document(callId).update(update).addOnSuccessListener(v->{answerButton.setVisibility(View.GONE);rejectButton.setVisibility(View.GONE);muteButton.setVisibility(View.VISIBLE);if(mediaType.equals("video"))cameraButton.setVisibility(View.VISIBLE);hangupButton.setVisibility(View.VISIBLE);watchCall();watchCandidates(remoteUid);status.setText("Подключаемся…");}).addOnFailureListener(e->fail(e.getMessage()));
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
    private void hangup(String state){
        if(finishingCall)return;finishingCall=true;
        if(callId!=null)db.collection("calls").document(callId).update("status",state).addOnCompleteListener(t->cleanupAndFinish());
        else cleanupAndFinish();
    }
    private void cleanupAndFinish(){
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
