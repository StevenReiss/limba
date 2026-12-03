/********************************************************************************/
/*                                                                              */
/*              LimbaMain.java                                                  */
/*                                                                              */
/*      Language Intelligence Model as a Bubbles Assistant main program         */
/*                                                                              */
/********************************************************************************/
/*      Copyright 2011 Brown University -- Steven P. Reiss                    */
/*********************************************************************************
 *  Copyright 2011, Brown University, Providence, RI.                            *
 *                                                                               *
 *                        All Rights Reserved                                    *
 *                                                                               *
 * This program and the accompanying materials are made available under the      *
 * terms of the Eclipse Public License v1.0 which accompanies this distribution, *
 * and is available at                                                           *
 *      http://www.eclipse.org/legal/epl-v10.html                                *
 *                                                                               *
 ********************************************************************************/


package edu.brown.cs.limba.limba;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.Reader;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.StringTokenizer;
import java.util.TreeMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.w3c.dom.Element;

import dev.langchain4j.chain.ConversationalRetrievalChain;
import dev.langchain4j.exception.UnresolvedModelServerException;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel.OllamaChatModelBuilder;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.service.AiServices;
import io.github.ollama4j.OllamaAPI;
import io.github.ollama4j.models.response.Model;
import io.github.ollama4j.utils.Options;
import io.github.ollama4j.utils.OptionsBuilder;

import edu.brown.cs.ivy.exec.IvyExec;
import edu.brown.cs.ivy.file.IvyFile;
import edu.brown.cs.ivy.file.IvyFileLocker;
import edu.brown.cs.ivy.file.IvyFormat;
import edu.brown.cs.ivy.file.IvyIncludeReader;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.jcomp.JcompControl;
import edu.brown.cs.ivy.mint.MintControl;
import edu.brown.cs.ivy.mint.MintConstants.CommandArgs;
import edu.brown.cs.ivy.xml.IvyXml;
import edu.brown.cs.ivy.xml.IvyXmlReader;
import edu.brown.cs.ivy.xml.IvyXmlWriter;

public final class LimbaMain implements LimbaConstants
{


/********************************************************************************/
/*                                                                              */
/*      Main program                                                            */
/*                                                                              */
/********************************************************************************/

public static void main(String [] args)
{
   LimbaMain lm = new LimbaMain(args);
   lm.process();
}



/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private String mint_id;
private Properties limba_props;
private String ollama_host;
private int ollama_port;
private String ollama_usehost;
private String alt_host;
private int alt_port;
private String alt_usehost;
private String ollama_model;
private LimbaModelType model_type;
private Map<String,String> model_map;
private boolean server_mode;
private File input_file;
private OllamaAPI ollama_api;
private String anthropic_key;
private String openai_key;
private String gemini_key;
private boolean raw_flag;
private Options generate_options;
private LimbaCommandFactory command_factory;
private LimbaRag rag_model;
private Map<String,String> key_map;
private boolean remote_files;
private File log_file;
private IvyLog.LogLevel log_level;
private boolean log_stderr;
private JcompControl jcomp_main;
private LimbaMonitor msg_server;
private String user_style;
private String user_context;
private Set<String> inited_models;
private String workspace_name;
private Map<String,LimbaChatter> chat_interfaces;
private PrintWriter limba_transcript;
private long   start_time;
private Lock rag_lock;
private IvyFileLocker workspace_lock;

private static final String SPLIT_PATTERN;
private static boolean http_log = true;

static {
   String split = "^\\s*//\\s*Version\\s+\\d+$";
   SPLIT_PATTERN = split;
}



/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

private LimbaMain(String [] args)
{
   mint_id = null;
   log_level = IvyLog.LogLevel.DEBUG;
   String home = System.getProperty("user.home");
   File f1 = new File(home);
   log_file = new File(f1,"limba.log");
   log_stderr = false;
   rag_lock = new ReentrantLock();
   start_time = 0;
   
   File f2 = new File(f1,".bubbles");
   File f3 = new File(f2,"Limba.props");
   limba_props = new Properties();
   try {
      InputStream ins = getClass().getClassLoader().getResourceAsStream("Limba.props");
      if (ins != null) limba_props.loadFromXML(ins);
    }
   catch (IOException e) {
      IvyLog.logE("LIMBA","Problem loading system properties");
    }
   try (InputStream ins1 = new FileInputStream(f3)) {
      limba_props.loadFromXML(ins1);
    }
   catch (FileNotFoundException e) { }
   catch (IOException e) {
      IvyLog.logE("LIMBA","Problem loading user properties");
    }
   
   ollama_host = getProperty("Limba.ollama.host","localhost");
   ollama_port = getIntProperty("Limba.ollama.port",11434);
   ollama_usehost = null;
   alt_host = getProperty("Limba.ollama.althost","localhost");
   alt_port = getIntProperty("Limba.ollama.altport",11434);
   alt_usehost = null;
   server_mode = false;
   ollama_model = getProperty("Limba.ollama.model","qwen3-coder:latest");
   workspace_name = null;
   input_file = null;
   raw_flag = false;
   rag_model = null;
   generate_options = new OptionsBuilder().build();
   command_factory = null;
   key_map = new HashMap<>();
   key_map.put("LANGUAGE","java");
   remote_files = false;
   jcomp_main = new JcompControl();
   user_style = "";
   user_context = "";
   ollama_api = null;
   anthropic_key = null;
   openai_key = null;
   gemini_key = null;
   model_map = new HashMap<>();
   inited_models = new HashSet<>();
   chat_interfaces = new HashMap<>();
   limba_transcript = null;
   workspace_lock = null;

   scanArgs(args);
}



/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

String getModel()                       { return ollama_model; }

OllamaAPI getOllama()                   { return ollama_api; }

boolean getRawFlag()                    { return raw_flag; }

Options getOllamaOptions()              { return generate_options; }

String getUrl()
{
   return "http://" + ollama_host + ":" + ollama_port;
}


Map<String,String> getKeyMap()          { return key_map; }

void setKeyMap(String key,String val)
{
   if (val == null) key_map.remove(key);
   else key_map.put(key,val);
}

boolean getRemoteFileAccess()           { return remote_files; }

LimbaMonitor getMessageServer()             { return msg_server; }
public MintControl getMintControl()     
{
   return msg_server.getMintControl();
}


void setupMessageServer(String mintid)
{
   mint_id = mintid;
   msg_server = new LimbaMonitor(this,mint_id);
}

JcompControl getJcompControl()          { return jcomp_main; }

String getUserStyle()                   { return user_style; }

String getUserContext()                 { return user_context; }
void setUserStyle(String s)     
{
   if (s == null) s = "";
   else if (!s.isEmpty() && !s.startsWith("\n")) s = "\n" + s;
   user_style = s;
}


void setUserContext(String s)           
{
   if (s == null) s = "";
   else if (!s.isEmpty() && !s.startsWith("\n")) s = "\n" + s;
   user_context = s;
}

String getWorkspace()                   { return workspace_name; }
void setWorkspace(String nm)
{
   if (workspace_name != null) {
      if (workspace_name.equals(nm)) return;
      if (workspace_lock != null) {
         IvyLog.logD("LIMBA","Workspace lock released");
         workspace_lock.unlock();
         workspace_lock = null;
       }
    }
   workspace_name = nm;
   
   IvyLog.logD("LIMBA","Setting workspace to " + nm);
   
   String tmp = System.getProperty("java.io.tmpdir");
   File t1 = new File(tmp);
   File lockf = new File(t1,"limba_" + nm + ".lock");
   workspace_lock = new IvyFileLocker(lockf);
   if (!workspace_lock.tryLock()) {
      IvyLog.logW("LIMBA","Limba already running in " + nm);
      System.exit(0);
    }
   IvyLog.logD("LIMBA","Workspace lock obtained " + lockf);
   Runtime.getRuntime().addShutdownHook(new Unlocker());
   lockf.deleteOnExit();
}


private class Unlocker extends Thread {

   Unlocker() {
      super("Unlocker");
    }
   
   @Override public void run() {
      if (workspace_lock != null) {
         workspace_lock.unlock();
       }
    }
   
}       // end of inner class Unlocker


boolean setModel(String model)
{
   if (model != null) {
      Map<String,LimbaModelType> models = listModels();
      model_type = models.get(model);
      if (model_type == null) {
         IvyLog.logI("LIMBA","Model " + model + " not found");
         model = null;
       }
      else {
         String nm = model_map.get(model);
         if (nm != null) model = nm;
       }
    }
   
   ollama_model = model;
   if (model == null) model_type = null;
   
   transcriptModel();
// chat_interfaces.clear();

   return true;
}


boolean checkModel(String model)
{
   if (model == null) return false;
   if (getOllama() == null && openai_key == null && anthropic_key == null) return true;
   
   Map<String,LimbaModelType> models = listModels();
   if (models.get(model) != null) return true;
   
   return false;
}


String getProperty(String id,String dflt)
{
   return limba_props.getProperty(id,dflt);
}


int getProperty(String id,int dflt)
{
   String s = limba_props.getProperty(id,null);
   if (s == null || s.isBlank()) return dflt;
   try {
      return Integer.parseInt(s);
    }
   catch (NumberFormatException e) { }
   return dflt;
}


boolean getProperty(String id,boolean dflt)
{
   String s = limba_props.getProperty(id,null);
   if (s == null || s.isBlank()) return dflt;
   s = s.trim();
   if ("tT1yY".indexOf(s.charAt(0)) >= 0) return true;
   if ("fF0nN".indexOf(s.charAt(0)) >= 0) return false;    
   
   return dflt;
}


int getIntProperty(String id,int dflt)
{
   String v = limba_props.getProperty(id);
   if (v == null) return dflt;
   
   try {
      return Integer.parseInt(v);
    }
   catch (NumberFormatException e) { }
   
   return dflt;
}


Map<String,LimbaModelType> listModels()
{
   Map<String,LimbaModelType> rslt = new TreeMap<>();
   
   if (getOllama() != null) {
     try {
         List<Model> models = getOllama().listModels();
         for (Model m : models) {
            rslt.put(m.getName(),LimbaModelType.OLLAMA_MODEL);
          }
       }
     catch (Exception e) {
        IvyLog.logE("LIMBA","Problem getting ollama models",e);
      }
    }
   
   if (openai_key != null) {
      HttpClient client = HttpClient.newHttpClient();
      HttpRequest rqst = HttpRequest.newBuilder()
            .uri(URI.create("https://api.openai.com/v1/models"))
            .header("Authorization","Bearer " + openai_key)
            .GET()
            .build();
      try {
         HttpResponse<String> resp = client.send(rqst,
               HttpResponse.BodyHandlers.ofString());
         if (resp.statusCode() == 200) {
            JSONObject jo = new JSONObject(resp.body());
            JSONArray data = jo.getJSONArray("data");
            for (int i = 0; i < data.length(); ++i) {
               JSONObject mjo = data.getJSONObject(i);
               String nm = mjo.getString("id");
               rslt.put(nm,LimbaModelType.OPENAI_MODEL);
             }
          }
       }
      catch (Exception e) { 
         IvyLog.logE("LIMBA","Problem getting openai models",e);
       }
    }
   
   if (anthropic_key != null) {
      HttpClient client = HttpClient.newHttpClient();
      HttpRequest rqst = HttpRequest.newBuilder()
            .uri(URI.create("https://api.anthropic.com/v1/models"))
            .header("x-api-key",anthropic_key)
            .header("anthropic-version","2023-06-01")
//          .header("Content-Type","application/json")
            .header("Accept","application/json")
            .GET()
            .build();
      try {
         HttpResponse<String> resp = client.send(rqst,
               HttpResponse.BodyHandlers.ofString());
         if (resp.statusCode() == 200) {
            IvyLog.logD("LIMBA","ANTRHOPIC MODELS: " + resp.body());
          }
       }
      catch (Exception e) { 
         IvyLog.logE("LIMBA","Problem getting antrhopic models",e);
       }
    }
   
   if (gemini_key != null) {
      HttpClient client = HttpClient.newHttpClient();
      HttpRequest rqst = HttpRequest.newBuilder()
            .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models"))
            .header("x-goog-api-key",gemini_key)
            .header("Accept","application/json")
            .GET()
            .build();
      try {
         HttpResponse<String> resp = client.send(rqst,
               HttpResponse.BodyHandlers.ofString());
         if (resp.statusCode() == 200) {
            JSONObject jo = new JSONObject(resp.body());
            JSONArray mdls = jo.getJSONArray("models");
            for (int i = 0; i < mdls.length(); ++i) {
               JSONObject mjo = mdls.getJSONObject(i);
               String id = mjo.getString("name");
               String nm = mjo.getString("displayName");
               rslt.put(nm,LimbaModelType.GEMINI_MODEL);
               model_map.put(nm,id);
             }
          }
       }
      catch (Exception e) { 
         IvyLog.logE("LIMBA","Problem getting google-gemini models",e);
       }
    }
   
   return rslt;
}


public String getPrompt(String cmd)
{
   InputStream ins = getClass().getClassLoader().getResourceAsStream("resources/prompts.xml");
   if (ins == null) {
      ins = getClass().getClassLoader().getResourceAsStream("prompts.xml");
    }
   if (ins == null) return null;
   Element xml = IvyXml.loadXmlFromStream(ins);
   if (xml == null) return null;
   String base = null;
   String ptxt = null;
   for (Element pmpt : IvyXml.children(xml,"PROMPT")) {
      String what = IvyXml.getAttrString(pmpt,"COMMAND");
      Set<String> whats = new HashSet<>();
      if (what != null) {
         StringTokenizer tok = new StringTokenizer(what," ,;");
         while (tok.hasMoreTokens()) {
            whats.add(tok.nextToken());
          }
       }
      if (what == null) base = IvyXml.getText(pmpt).trim();
      else if (what.equals(cmd) || whats.contains(cmd)) {
         ptxt = IvyXml.getText(pmpt).trim();
         if (IvyXml.getAttrBool(pmpt,"COMPLETE")) {
            base = null;
            break;
          }
       }
    }
   
   if (base == null) return ptxt;
   if (ptxt == null) return base;
   return base + " " + ptxt;
}
/********************************************************************************/
/*                                                                              */
/*      Argument processing                                                     */
/*                                                                              */
/********************************************************************************/

private void scanArgs(String [] args)
{
   for (int i = 0; i < args.length; ++i) {
      if (args[i].startsWith("-")) {
         if (i+1 < args.length) {
            if (args[i].startsWith("-m")) {                     // -m <mint id>
               mint_id = args[++i];
               server_mode = true;
               continue;
             }
            else if (args[i].startsWith("-h")) {                // -host <ollama host>
               ollama_host = args[++i];
               continue;
             }
            else if (args[i].startsWith("-p")) {                // -port <ollama port>
               try {
                  ollama_port = Integer.parseInt(args[++i]);
                }
               catch (NumberFormatException e) {
                  badArgs();
                }
               continue;
             }
            else if (args[i].startsWith("-u")) {                // -use <ollama actual host>
               ollama_usehost = args[++i];
               continue;
             }
            else if (args[i].startsWith("-alth")) {             // -althost <ollama host>
               alt_host = args[++i];
               continue;
             }
            else if (args[i].startsWith("-altp")) {             // -altport <ollama port>
               try {
                  alt_port = Integer.parseInt(args[++i]);
                }
               catch (NumberFormatException e) {
                  badArgs();
                }
               continue;
             }
            else if (args[i].startsWith("-altu")) {             // -altuse <ollama usehost>
               alt_usehost = args[++i];
               continue;
             }
            else if (args[i].startsWith("-l")) {                // -l <llama model>
               ollama_model = args[++i];
               continue;
             }
            else if (args[i].startsWith("-f")) {                // -f <input file>
               input_file = new File(args[++i]);
               continue;
             }
            else if (args[i].startsWith("-L")) {                // -Log <logfile>
               setLog(args[++i]);
               continue;
             }
            else if (args[i].startsWith("-O")) {                // -Output (to stderr)
               log_stderr = true;
             }
            else if (args[i].startsWith("-TX")) {               // -TX (clear) <file>
               transcriptStart(args[++i],false);
               continue;
             }
            else if (args[i].startsWith("-T")) {                // -Transcript <file>
               transcriptStart(args[++i],true);
               continue;
             }
          }
         if (args[i].startsWith("-")) {
            if (args[i].startsWith("-remote")) {                // -remoteFileAccess
               remote_files = true;
             }
            else if (args[i].startsWith("-D")) {                // -DEBUG
               log_level = IvyLog.LogLevel.DEBUG;
               // set log level
             }
            else badArgs();
          }
         else {
            badArgs();
          }
       }
    }

   if (alt_host != null && alt_host.equals(ollama_host) && alt_port == ollama_port) {
      alt_host = null;
      alt_port = 0;
    }
}


private void setLog(String file) 
{
   long now = System.currentTimeMillis();
   int idx = file.indexOf(".log");
   if (idx < 0) {
      log_file = new File(file);
      return;
    }
   for (int i = 0; i < 20; ++i) {
      String fnm = file;
      if (i > 0) {
         fnm = fnm.substring(0,idx) + "_" + i + ".log";
       }
      File f1 = new File(fnm);
      if (f1.exists() && now - f1.lastModified() < 10000) continue;
      log_file = f1;
      return;
    }
   log_file = new File(file);
}



private void badArgs()
{
   System.err.println("LIMBA: limba [-host <ollama host>] [-port <ollama port>] ");
   System.err.println("          [-llama <llama model>] [-m <mint id>]");
   System.err.println("          [-sh host -sp port]");
   System.err.println("          [-directory <project file or directory>] [-interactive]");
   System.exit(1);
}



/********************************************************************************/
/*                                                                              */
/*      Processing methods                                                      */
/*                                                                              */
/********************************************************************************/

private void process()
{
   msg_server = null;

   IvyLog.setupLogging("LIMBA",true);
   IvyLog.setLogLevel(log_level);
   IvyLog.setLogFile(log_file);
   IvyLog.useStdErr(log_stderr);

   IvyLog.logD("LIMBA","Running with " + getUrl() + " " + getModel() + " " +
         new Date());

   boolean fg = startOllama(ollama_host,ollama_port,ollama_usehost);
   if (!fg) {
      IvyLog.logD("LIMBA","Try alternate host " + alt_host + ":" + alt_port);
      if (alt_host != null && alt_port != 0) {
         fg = startOllama(alt_host,alt_port,alt_usehost);
         if (fg) {
            ollama_host = alt_host;
            ollama_port = alt_port;
            ollama_usehost = alt_usehost;
          }
       }
    }
   
   anthropic_key = getProperty("Limba.anthropic.api.key",null);
   if (anthropic_key == null || anthropic_key.isEmpty() || anthropic_key.equals("*")) {
      anthropic_key = null;
    }
   openai_key = getProperty("Limba.openai.api.key",null);
   if (openai_key == null || openai_key.isEmpty() || openai_key.equals("*")) {
      openai_key = null;
    }
   gemini_key = getProperty("Limba.gemini.api.key",null);
   if (gemini_key == null || gemini_key.isEmpty() || gemini_key.equals("*")) {
      gemini_key = null;
    }
   
   if (!fg && anthropic_key == null && openai_key == null && gemini_key == null) {
      System.err.println("No LLM models available: ollama not running, no API keys");
      System.exit(1);
    }

   if (getModel() != null) {
      setModel(ollama_model);
    }

   rag_model = null;
   chat_interfaces.clear();

   command_factory = new LimbaCommandFactory(this);

   if (server_mode && mint_id != null) {
      setupMessageServer(mint_id);
    }

   if (input_file != null) {
      try (Reader fr = new IvyIncludeReader(input_file.getPath())) {
         processXmlFile(fr);
       }
      catch (IOException e) {
         IvyLog.logE("LIMBA","Problem reading input file " + input_file,e);
       }
    }

   if (server_mode) {
      if (getProperty("Limba.start.rag",true)) {
         RagStarter rb = new RagStarter();
         rb.start();
       }
      boolean haveping = msg_server.sendPing();
      synchronized (this) {
         for ( ; ; ) {
            // wait for explicit exit command
            try {
               wait(10000);
             }
            catch (InterruptedException e) { }
            boolean chk = msg_server.sendPing();
            if (haveping && !chk) break;
            else if (!haveping && chk) haveping = true;
          }
       }
    }
   
   transcriptEnd();
}



/********************************************************************************/
/*                                                                              */
/*      Transcript methods                                                      */
/*                                                                              */
/********************************************************************************/

void transcriptStart(String nm,boolean append)
{
   nm = nm.replace("~",System.getProperty("user.home"));
   IvyLog.logD("LIMBA","Start transcript " + nm);
   File ft = new File(nm);
   boolean fg = ft.exists() && append;
   start_time = System.currentTimeMillis();
   try {
      limba_transcript = new PrintWriter(new FileWriter(ft,append),true);
      if (!fg) {
         transcript("<html>");
       }
      transcriptMessage(new Date().toString());
      transcriptModel();
    }
   catch (IOException e) {
      IvyLog.logE("LIMBA","Can't open transcript file " + ft);
    }
}


void transcriptEnd()
{
   if (limba_transcript != null) {
      transcriptMessage("Total Time: " + (System.currentTimeMillis()-start_time));
    }
}

private void transcriptModel() 
{
   if (limba_transcript != null) {
      if (ollama_model != null) {
         transcriptMessage("Using model " + ollama_model);
       }
    }
}



void transcript(String cnts)
{
   if (limba_transcript == null) return;
   
   limba_transcript.println(cnts);
   limba_transcript.flush();
}


void transcriptResponse(String cnts)
{
   if (limba_transcript == null) return;
   
   String text = IvyFormat.formatText(cnts);
   String disp = "<div align='left'><p><font color='black'>" + text +
         "</font></p></div>";
   transcript(disp);
   
   transcript("<br><hl><br>");
}


void transcriptRequest(String cnts)
{
   if (limba_transcript == null) return;
   
   String text = IvyFormat.formatText(cnts);
   
   String disp = "<div align='right'><p style='text-indent: 50px;'><font color='blue'>" + text + 
         "</font></p></div>";
   transcript(disp);
}


void transcriptAgent(String cnts)
{
   if (limba_transcript == null) return;
   
   String text = IvyFormat.formatText(cnts);
   IvyLog.logD("LIMBA","Agent " + cnts);
   String disp = "<br><div align='left'><p><font color='darkmagenta'>AGENT: " + text +
         "</font></p></div>";
   transcript(disp);
}


void transcriptMessage(String cnts)
{
   if (limba_transcript == null) return;
   
   String text = IvyFormat.formatText(cnts);
   String disp = "<br><div align='center'><p><font color='darkgreen'>" + text +
         "</font></p></div><br>";
   transcript(disp);
}


/********************************************************************************/
/*                                                                              */
/*      Process multiple queries/commands                                       */
/*                                                                              */
/********************************************************************************/

private void processXmlFile(Reader fr)
{
   try (IvyXmlReader xr = new IvyXmlReader(fr)) {
      for ( ; ; ) {
         String xmlstr = xr.readXml();
         if (xmlstr == null) break;
         IvyLog.logD("LIMBA","Process XML command: " + xmlstr);
         Element xml = IvyXml.convertStringToXml(xmlstr);
         try {
            LimbaCommand cmd = setupLimbaCommand(xml);
            try (IvyXmlWriter xw = new IvyXmlWriter()) {
               xw.begin("RESULT");
               cmd.process(xw);
               xw.end("RESULT");
               IvyLog.logD("LIMBA","LIMBA RESULT for " + 
                     cmd.getCommandName() + ": " + xw.toString());
               System.err.println("DONE command " + cmd.getCommandName());
             }
            catch (Throwable t) {
               IvyLog.logE("LIMBA",
                   "Problem prcessing command " + cmd.getCommandName(),t);
             }
          }
         catch (LimbaException e) {
            IvyLog.logE("LIMBA","Bad command",e);
          }
       }
    }
   catch (IOException e) {}
}


LimbaCommand setupLimbaCommand(Element xml) throws LimbaException
{
   String cmd = IvyXml.getAttrString(xml,"DO");
   LimbaCommand lcmd = command_factory.createCommand(xml);
   if (lcmd == null) {
      throw new LimbaException("Invalid command " + cmd);
    }

   return lcmd;
}



/********************************************************************************/
/*                                                                              */
/*      RAG processing                                                          */
/*                                                                              */
/********************************************************************************/

LimbaRag getRagModel()                  { return rag_model; }



void setupRag(List<String> files)
{
   IvyLog.logD("LIMBA","Get sources from bubbles " + workspace_name + " " +
      msg_server);
   
   List<File> sources = null;
   if (files != null) {
      sources = new ArrayList<>();
      for (String s : files) {
         File fs = new File(s);
         sources.add(fs);
       }
      rag_model = null;
    }
   else if (msg_server == null) {
      rag_model = null;
    }
   else {
      sources = msg_server.getSources();
    }
   
   if (sources != null) {
      IvyLog.logD("LIMBA","Found " + sources.size() + " sources");
      int mxsrc = getProperty("Limba.rag.max",10000);
      if (sources != null && !sources.isEmpty() && 
            workspace_name != null && sources.size() <= mxsrc) {
         rag_lock.lock();
         try {
            if (rag_model == null) {
               rag_model = new LimbaRag(this,sources,workspace_name);
               rag_model.getContentRetriever();
               IvyLog.logD("LIMBA","RAG model setup");
             }
          }
         finally {
            rag_lock.unlock();
          }
       }
      else {
         rag_model = null;
       }
    }
}


private final class RagStarter extends Thread {
   
   RagStarter() {
      super("RagBuilder");
    }
   
   @Override public void run() {
      setupRag(null);
    }
   
}       // end of inner class RagBuilder


/********************************************************************************/
/*                                                                              */
/*      Issue long ollama query                                                 */
/*                                                                              */
/********************************************************************************/

String askOllama(String cmd,boolean usectx) throws Exception
{
   return askOllama(cmd,usectx,null,null,
         null,null,true);
}


String askOllamaWithRetry(String cmd0,boolean usectx) throws Exception
{
   String cmd = cmd0;
   String resp = null;
   for (int i = 0; i < 3; ++i) {
      try {
         resp = askOllama(cmd,usectx);
         if (!resp.contains("<function=")) {
            break;
          }
       }
      catch (Exception e) {
         if (i == 2) throw e;
         IvyLog.logD("LIMBA","Ollama exception",e);
       }
      IvyLog.logD("LIMBA","Need to retry the query to ollama");
      if (i == 0) { 
         cmd += "\nThe previous response included a failed attempt at making an agent call. ";
         cmd += "Try again.\n";
       }
    }
   
   return resp;
}


String askOllama(String cmd0,boolean usectx,ChatMemory history,
      EnumSet<LimbaToolSet> tools,Map<String,Object> context,String model,
      boolean record)
   throws Exception
{
   long start = System.currentTimeMillis();
   
   if (key_map != null) {
      if (context == null) context = new HashMap<>(key_map);
      else context.putAll(key_map);
    }
   
   String cmd = cmd0;
   if (user_style != null && !user_style.isBlank()) {
      if (context == null) context = new HashMap<>();
      context.putIfAbsent("STYLE",user_style);
    }
   if (user_context != null && !user_context.isBlank()) {
      if (context == null) context = new HashMap<>();
      context.putIfAbsent("CONTEXT",user_context);
    }
   cmd = IvyFile.expandText(cmd,context);
   
   if (model == null) model = getModel();
   if (model == null) return null;
   initializeModel(model);

   IvyLog.logD("LIMBA","Query " + usectx + " " + getModel() + " " +
         rag_model + "\n\t" +
         tools + " " + history + " " +
         Thread.currentThread().getName() + ":\n" + cmd);
   
   transcriptRequest(cmd);

   for (int i = 0; i < 3; ++i) {
      try {
         String resp = getChain(history,usectx,tools,
               context,null).chat(cmd);
         resp = cleanResponse(resp);
         IvyLog.logD("LIMBA","Context Response: " + resp);
         IvyLog.logD("LIMBA","------------------------\n\n");
         if (resp == null) resp = NO_RESPONSE; 
         transcriptResponse(resp);
         long time = System.currentTimeMillis() - start;
         transcriptMessage("Time: " + time + " ms");
         return resp;
       }
      catch (UnresolvedModelServerException e) {
         if (i != 2) {
            IvyLog.logE("LIMBA","Query failed, will retry",e);
          }
         else {
            throw e;
          }
       }
      catch (Throwable e) {
         if (e.getMessage().contains("trying to execute")) {
            if (i != 2) {
               IvyLog.logE("LIMBA","Query failed, will retry",e);
             }
            else {
               throw e;
             }
          }
         else {
            IvyLog.logE("LIMBA","Problem with chained response",e);
            break;
          }
       }
    }
   
   String rslt = NO_RESPONSE;
   transcriptResponse(rslt);
   return rslt;
}



public String askOllamaWithFunctions(String cmd,boolean usectx,
      ChatMemory history,EnumSet<LimbaToolSet> tools,Map<String,Object> context,String model)
   throws Exception
{
   String send = cmd;
   String resp = null;
   boolean retrymsg = false;
   for (int i = 0; i < 20; ++i) {
      resp = askOllama(send,usectx,
            history,tools,
            context,model,
            send.equals(cmd));  
      send = cmd;
      if (resp != null && 
            !resp.contains("<function=get") && 
            !resp.equals(NO_RESPONSE)) {
         break;
       }
      
      if (resp != null && resp.contains("<function")) {
         String rply = handleAgentCall(resp,context);
         transcriptMessage("OLLAMA BAD AGENT CALL");
         IvyLog.logI("LIMBA","Ollama missed agent call: " + resp);
         if (rply != null) {
            send = rply;
            --i;
            continue;
          }
       }
      else if (resp == null || resp.contains("No response form LLM")) {
         IvyLog.logI("LIMBA","Ollama no response from LLM: " + resp);
         transcriptMessage("OLLAMA -- NO RESONSE FROM LLM");
       }
      
      if (!retrymsg && resp != null && !resp.equals(NO_RESPONSE)) {
         retrymsg = true;
         cmd += "\nThe previous response included a failed attempt at making an agent call. ";
         cmd += "Try again.\n";
         send = cmd;
       }
      resp = NO_RESPONSE;
    }
   
   return resp;
}


private String handleAgentCall(String text,Map<String,?> context)
{
   int idx0 = text.indexOf("<function");
   int idx1 = text.lastIndexOf("</function>");
   if (idx0 < 0 || idx1 < 0) return null;
   text = text.substring(idx0,idx1+11);
   
   int idx2 = text.indexOf("=");
   int idx3 = text.indexOf(">",idx2);
   String fct = text.substring(idx2+1,idx3).trim();
   if (fct.isEmpty()) return null;
   
   List<String> args = new ArrayList<>();
   for ( ; ; ) {
      int idx4 = text.indexOf("<parameter",idx3);
      if (idx4 < 0) break;
      int idx5 = text.indexOf(">",idx4);
      int idx6 = text.indexOf("</parameter",idx4);
      if (idx5 < 0 || idx6 < 0) return null;
      String arg = text.substring(idx5+1,idx6).trim();
      args.add(arg);
      idx3 = idx6;
    }
   
   Method method = null;
   Class<?> agent = null;
   for (Class<?> cls : AGENT_CLASSES) {
      for (Method m : cls.getMethods()) {
         if (m.getName().equals(fct)) {
            agent = cls;
            method = m;
            break;
          }
       }
    }
   if (method == null) return null;
   if (method.getParameterCount() != args.size()) return null;
   Object [] argarr = new Object[method.getParameterCount()];
   Class<?> [] ptyps = method.getParameterTypes();
   for (int i = 0; i < ptyps.length; ++i) {
      String arg = args.get(i);
      if (ptyps[i] == String.class) {
         argarr[i] = arg;
       }
      else if (ptyps[i] == int.class) {
         try {
            int v = Integer.parseInt(arg);
            argarr[i] = v;
          }
         catch (NumberFormatException e) {
            return null;
          }
       }
      else if (ptyps[i] == long.class) {
         try {
            long v = Long.parseLong(arg);
            argarr[i] = v;
          }
         catch (NumberFormatException e) {
            return null;
          }
       }
    }
   
   EnumSet<LimbaToolSet> toolset = EnumSet.allOf(LimbaToolSet.class);
   List<Object> tools = getTools(toolset,context);
   Object tool = null;
   for (Object o : tools) {
      if (o.getClass() == agent) {
         tool = o;
         break;
       }
    }
   if (tool == null) return null;
   
   try {
      Object orslt = method.invoke(tool,argarr);
      if (orslt != null) {
         String rslt = orslt.toString();
         return rslt;
       }
    }
   catch (Throwable t) {
      IvyLog.logE("LIMBA","Problem invoking tool agent",t);
    }
   
   return null;
}


private LimbaChatter getChain(ChatMemory mem,boolean usectx,
      EnumSet<LimbaToolSet> toolids,Map<String,?> context,String model)
{
   if (model == null) model = getModel();
   if (model_type == null) return null;
   
   if (toolids == null) {
      toolids = EnumSet.of(LimbaToolSet.PROJECT);
    }
   String key = getKey(toolids,context,model,mem);

   LimbaChatter rslt = chat_interfaces.get(key);
   if (rslt != null) return rslt;
   
   ChatModel chat = null;
   boolean large = false;
   if (context != null && context.get("LARGE") != null) {
      large = true;
    }
   
   IvyLog.logD("LIMBA","Get chain with " + model_type + " " +
         model + " " + usectx + " " + toolids + " " + key);
   
   switch (model_type) {
      case OLLAMA_MODEL :
         OllamaChatModelBuilder bldr = OllamaChatModel.builder()
            .baseUrl(getUrl())
            .maxRetries(3)
            .timeout(Duration.ofMinutes(90))
            .temperature(0.0)
            .returnThinking(false)
            .think(false)
            .logRequests(http_log)
            .logResponses(http_log)
            .modelName(model);
         if (large) {
            bldr = bldr.numPredict(-1)             // 8192
               .numCtx(512000);             // 65536 -- dflt 4986
          }
         chat = bldr.build();
         break;
      case OPENAI_MODEL :
         chat = OpenAiChatModel.builder()
            .apiKey(openai_key)
            .modelName(model)
            .timeout(Duration.ofMinutes(90))
            .temperature(0.0)
            .returnThinking(false)
//          .think(false)
//          .numPredict(-1)             // 8192
//          .numCtx(256000)            
            .logRequests(http_log)
            .logResponses(http_log)
            .timeout(Duration.ofMinutes(90))
            .returnThinking(true)
            .maxRetries(3)
            .build();
         break;
      case ANTHROPIC_MODEL :
         chat = AnthropicChatModel.builder()
            .apiKey(anthropic_key)
            .modelName(model)
            .timeout(Duration.ofMinutes(90))
            .temperature(0.0)
            .returnThinking(false)
//          .think(false)
//          .numPredict(-1)             // 8192
//          .numCtx(256000)                  
            .logRequests(http_log)
            .logResponses(http_log)
            .timeout(Duration.ofMinutes(15))
            .returnThinking(true)
            .maxRetries(3)
            .build();
         break;
      case GEMINI_MODEL :
         chat = GoogleAiGeminiChatModel.builder()
            .apiKey(gemini_key)
            .modelName(model)
            .timeout(Duration.ofMinutes(90))
            .temperature(0.0)
            .returnThinking(false)
//          .think(false)
//          .numPredict(-1)             // 8192
//          .numCtx(256000)                      
            .logRequests(http_log)
            .logResponses(http_log)
            .timeout(Duration.ofMinutes(15))
            .returnThinking(true)
            .maxRetries(3)
            .allowCodeExecution(true)
            .build();
         break;
      default :
         return null;
    }

   ConversationalRetrievalChain.Builder bldr = ConversationalRetrievalChain.builder();
   bldr.chatModel(chat);

   ContentRetriever cr = null;
   if (rag_model == null && usectx) {
      setupRag(null);
    }
   if (rag_model != null && usectx) {
      cr = rag_model.getContentRetriever();
      IvyLog.logD("LIMBA","Using RAG");
    }
   if (cr == null) {
      cr = new EmptyContentRetriever();
    }

   bldr.contentRetriever(cr);
   if (mem != null) {
      bldr.chatMemory(mem);
      IvyLog.logD("LIMBA","Using memory " + mem);
    }

   List<Object> tools = getTools(toolids,context);

   // should pass in tool set and save chat_interface for those tools
   if (!tools.isEmpty()) {
      try {
         AiServices<LimbaAssistant> aib = AiServices.builder(LimbaAssistant.class)
            .chatModel(chat)
            .tools(tools)
            .contentRetriever(cr);
         if (mem != null) {
            aib.chatMemory(mem);
          }
         LimbaAssistant la = aib.build();
         IvyLog.logD("LIMBA","Built limba assistant " + la);
         rslt = la;
       }
      catch (Throwable t) {
         IvyLog.logE("LIMBA","Problem setting up tool suite",t);
       }
    }
   
   if (rslt == null) {
      ConversationalRetrievalChain chain = bldr.build();
      rslt = new ChainChatter(chain);
    }
   
   IvyLog.logD("LIMBA","Chat interface set for " + key);

   chat_interfaces.put(key,rslt);

   return rslt;
}



List<Object> getTools(EnumSet<LimbaToolSet> toolids,Map<String,?> context)
{
   List<Object> tools = new ArrayList<>();
   
   if (toolids.contains(LimbaToolSet.PROJECT)) {
      if (rag_model != null) {
         tools.add(new LimbaTools(this,rag_model.getFiles()));
         IvyLog.logD("LIMBA","Using project tools");
       }
      else {
         IvyLog.logE("LIMBA","no project found");
       }
    }
   
   if (toolids.contains(LimbaToolSet.STRUCTURE)) { 
      if (rag_model != null) {
         tools.add(new LimbaToolsStruct(this,rag_model.getFiles()));
         IvyLog.logD("LIMBA","Using structure tools");
       }
      else {
         IvyLog.logE("LIMBA","no project found");
       }
    }
   
   if (toolids.contains(LimbaToolSet.DEBUG)) {
      tools.add(new LimbaToolsDebug(this,context)); 
      IvyLog.logD("LIMBA","Using debug tools");
    }
   else if (toolids.contains(LimbaToolSet.STACK)) {
      tools.add(new LimbaToolsStack(this,context));  
      IvyLog.logD("LIMBA","Using stack tools");
    } 
   
   if (toolids.contains(LimbaToolSet.FAIT)) {
      tools.add(new LimbaToolsFait(this,context)); 
      IvyLog.logD("LIMBA","Using fait tools"); 
    }
   
   if (toolids.contains(LimbaToolSet.DIAD)) {
      tools.add(new LimbaToolsDiad(this,context)); 
      IvyLog.logD("LIMBA","Using diad tools");
    }
   
   return tools;
}


private String getKey(EnumSet<LimbaToolSet> tools,Map<String,?> context,String model,
      ChatMemory mem)
{
   String k = "*";
   if (!tools.isEmpty()) {
      k = tools.toString();
    }
   if (tools.contains(LimbaToolSet.DEBUG)) {
      k += "." + context.get("DEBUGID");
    }
   if (model != null) k += "." + model;
   if (mem != null) k += "." + mem.hashCode();

   return k;
}

void removeDebugContext(String debugid)
{
   for (Iterator<String> it = chat_interfaces.keySet().iterator(); it.hasNext(); ) {
      String key = it.next();
      if (key.contains("DEBUG") && key.contains(debugid + ".")) {
         it.remove();
       }
    }
}

private String cleanResponse(String resp) 
{
   if (resp == null) return null;
   resp = resp.replace("\u2192","->");
   resp = resp.replace("\342\206\222","->");
   resp = resp.replace("\u2190","<-");
   resp = resp.replace("\u2191","/\\");
   resp = resp.replace("\u2193","\\/");
   
   return resp;
}


private interface LimbaChatter {
   String chat(String msg);
}

private interface LimbaAssistant extends LimbaChatter {
   
   @dev.langchain4j.service.SystemMessage(
         "You are an objective tool handler. " +
         "Do not use thinking mode, do not write a thinking block, and output absolutely no reasoning. " +
         "Provide your answer directly."
   )
   
   String chat(String msg);
}

private class ChainChatter implements LimbaAssistant {

   private ConversationalRetrievalChain ret_chain;
   
   ChainChatter(ConversationalRetrievalChain chain) {
      ret_chain = chain;
    }
   
   @Override public String chat(String msg) {
      return ret_chain.execute(msg);
    }

}       // end of inner class ChainChatter



private static final class EmptyContentRetriever implements ContentRetriever {

   @Override public List<Content> retrieve(Query query) {
      return new ArrayList<>();
    }

}


/********************************************************************************/
/*                                                                              */
/*      Response extraction methods                                             */
/*                                                                              */
/********************************************************************************/

public static List<String> getJavaCode(String resp)
{
   Map<String,List<String>> frags = getCodeFragments(resp,"java");
   return frags.get("java");
}


public static void outputFragments(IvyXmlWriter xw,String resp)
{
   Map<String,List<String>> frags = getCodeFragments(resp,"java");
   for (Map.Entry<String,List<String>> ent : frags.entrySet()) {
      String key = ent.getKey().toUpperCase();
      switch (key) {
         case "JAVA" :
         case "IMAGE" :
            break;
         default :
            continue;
       }
      for (String s : ent.getValue()) {
         xw.cdataElement(key,s);
       }
    }
   Map<String,String> jdocs = getJavaDoc(resp,frags);
   if (jdocs != null) {
      for (Map.Entry<String,String> ent : jdocs.entrySet()) {
         xw.begin("JDOC");
         xw.field("NAME",ent.getKey());
         xw.cdata(ent.getValue());
         xw.end("JDOC");
       }
    }
   List<String> patches = getPatchCode(frags);
   if (patches != null) {
      for (String p : patches) {
         xw.cdataElement("PATCH",p);
       }
    }
}


static List<String> getPatchCode(Map<String,List<String>> frags)
{
   List<String> l1 = frags.get("patch");
   List<String> l2 = frags.get("diff");
   List<String> l3 = frags.get("*");
   
   List<String> rslt = new ArrayList<>();
   if (l1 != null) {
      rslt.addAll(l1);
    }
   if (l2 != null) {
      rslt.addAll(l2);
    }
   if (rslt.isEmpty() && l3 != null) {
      rslt.addAll(l3);
    }
   if (rslt.isEmpty()) return null;
   
   return rslt;
}


static Map<String,List<String>> getCodeFragments(String resp,String find)
{
   Map<String,List<String>> rslt = new HashMap<>();
   
   if (find != null) {
      rslt.put(find,new ArrayList<>());
    }
  
   if (resp == null) return rslt;
   
   int start = 0;
   for ( ; ; ) {
      int idx0 = resp.indexOf("```",start);
      if (idx0 < 0) break;
      int idx1 = resp.indexOf("\n",idx0);
      if (idx1 < 0) {
         break;
       }
      String type = resp.substring(idx0+3,idx1).trim();
      if (type.isBlank()) {
         idx1 = idx0 + 3;
         char c = resp.charAt(idx1+1);
         if (c > 128) {
            type = "image";
          }
         else if (c == '[' || c == '{') {
            type = "json";
          }
         else type = "*";
         // check for patch/diff result
       }
      else idx1 = idx1+1;
      int idx2 = resp.indexOf("```",idx1);
      if (idx2 < 0)  {
         break;
       }
      else {
         List<String> ret = rslt.get(type);
         if (ret == null) {
            ret = new ArrayList<>();
            rslt.put(type,ret);
          }
         extractFragments(resp.substring(idx1,idx2),ret);
         start = idx2+3;
       }
    }
   
   return rslt;
}



private static void extractFragments(String text,List<String> rslt)
{
   String [] elements = text.split(SPLIT_PATTERN);
   for (String s : elements) {
      rslt.add(s);
    }
}


public static Map<String,String> getJavaDoc(String resp,Map<String,List<String>> frags)
{
   Map<String,String> jcodes = null;
   jcodes = checkForJavaDocJson(frags);
   
   if (jcodes == null) {
      List<String> jc = frags.get("java");
      if (jc != null) {
         jcodes = new LinkedHashMap<>();
         for (int i = 0; i < jc.size(); ++i) {
            String s = jc.get(i);
            jcodes.put(String.valueOf(i),s);
          }      
       }
    }
   if (jcodes == null && resp.startsWith("/*")) {
      jcodes = new LinkedHashMap<>();
      jcodes.put("0",resp);
    }
   
   if (jcodes == null || jcodes.isEmpty()) return null;
   
   Map<String,String> rslt = new LinkedHashMap<>();
   for (Map.Entry<String,String> ent : jcodes.entrySet()) {
      // need to isolate actual name from javadoc if possible
      String fct = ent.getKey();
      String jcode = ent.getValue();
      int idx0 = jcode.indexOf("/**");
      if (idx0 < 0) continue;
      int idx1 = jcode.indexOf("*/",idx0);
      if (idx1 < 0) continue;
      int idx2 = jcode.indexOf("\n",idx1);
      if (idx2 > 0) idx1 = idx2+1;
      else idx1 = jcode.length();
      String jdoc = jcode.substring(idx0,idx1);
      if (!jdoc.endsWith("\n")) jdoc += "\n";
      rslt.put(fct,jdoc);
    }
   
   return rslt;
}



private static Map<String,String> checkForJavaDocJson(Map<String,List<String>> frags)
{
   Map<String,String> jcodes = new LinkedHashMap<>();
   
   List<String> jsons = frags.get("json");
   List<String> other = frags.get("*");
   if (other != null && jsons == null) jsons = other;
   else if (other != null) jsons.addAll(other);
   if (jsons == null || jsons.isEmpty()) return null;
  
   for (String resp1 : jsons) {
      if (!resp1.startsWith("[") && !resp1.startsWith("{")) {
         int idx = resp1.indexOf("\"NAME\"");
         if (idx < 0) continue;
         int idx1 = resp1.lastIndexOf("{",idx);
         int idx2 = resp1.lastIndexOf("[",idx);
         if (idx1 < 0) continue;
         int idx3 = resp1.indexOf("]",idx);
         if (idx2 < 0 || idx2 > idx1) {
            // { .. } only
            idx2 = idx1;
            idx3 = resp1.indexOf("}",idx);
          }
         if (idx3 < 0) continue;
         resp1 = resp1.substring(idx2,idx3+1);
       }
      if (resp1.startsWith("[")) {
         try {
            JSONArray arr = new JSONArray(resp1);
            for (int i = 0; i < arr.length(); ++i) {
               JSONObject jo = arr.getJSONObject(i);
               jcodes.put(jo.getString("NAME"),jo.getString("DOC"));
             }
          }
         catch (JSONException e) { }
       }
      if (resp1.startsWith("{")) {
         try {
            JSONObject jo = new JSONObject(resp1);
            jcodes.put(jo.getString("NAME"),jo.getString("DOC"));
          }
         catch (JSONException e) { }
       }
    }
   
   if (jcodes == null || jcodes.isEmpty()) return null;
   
   return jcodes;
}



/********************************************************************************/
/*                                                                              */
/*      Start the ollama server if needed                                       */
/*                                                                              */
/********************************************************************************/

private boolean startOllama(String hostname,int port,String usehost)
{
   String host = "http://" + hostname + ":" + port + "/";

   IvyLog.logD("LIMBA","Starting OLLAMA at " + host);
   try {
      ollama_api = new OllamaAPI(host);
      ollama_api.setRequestTimeoutSeconds(5400L);
      for (int i = 0; i < 5; ++i) {
         boolean ping = ollama_api.ping();
         if (ping) {
            IvyLog.logD("LIMBA","OLLAMA started successfully on " + host);
            return true;
          }
       }
      IvyLog.logD("LIMBA","Pings failed to talk to ollama api");
    }
   catch (Throwable t) {
      IvyLog.logI("LIMBA","Problem with ollama on " + host + ": " + t);
    }

   return false;
}


private void initializeModel(String model)
{
   if (model == null) return;
   if (inited_models.contains(model)) return;
   inited_models.add(model);

   try {
      String host = "http://" + ollama_host + ":" + ollama_port + "/";
      String cmd = "limballama.csh " + model;
      if (ollama_usehost != null && !ollama_host.isEmpty()) {
         cmd += " " + ollama_usehost + " " + ollama_host;
       }
      else {
         cmd += " " + host;
       }
      IvyExec exec = new IvyExec(cmd,IvyExec.IGNORE_OUTPUT);
      IvyLog.logD("LIMBA","Running setup commands: " + exec.getCommand());
      exec.waitFor();
    }
   catch (IOException e) {
      IvyLog.logI("LIMBA","Problem prepping ollama: " + e);
    }

}


/********************************************************************************/
/*                                                                              */
/*      Setup bedrock for debugging                                             */
/*                                                                              */
/********************************************************************************/

private static final String BROWN_ECLIPSE = "/u/spr/java-2024-09/eclipse/eclipse";
private static final String BROWN_WS = "/u/spr/Eclipse/";
private static final String HOME_MAC_ECLIPSE =
   "/vol/Developer/java-2024-09/Eclipse.app/Contents/MacOS/eclipse";
private static final String HOME_MAC_WS = "/Users/spr/Eclipse/";
private static final String HOME_LINUX_ECLIPSE = "/pro/eclipse/java-2023-12/eclipse/eclipse";
private static final String HOME_LINUX_WS = "/home/spr/Eclipse/";

void setupBedrock(String workspace,String mint)
{
   IvyLog.logI("LIMBA","Starting bedrock/eclipse for debugging");

   File ec1 = new File(BROWN_ECLIPSE);
   File ec2 = new File(BROWN_WS);
   if (!ec1.exists()) {
      ec1 = new File(HOME_MAC_ECLIPSE);
      ec2 = new File(HOME_MAC_WS);
    }
   if (!ec1.exists()) {
      ec1 = new File(HOME_LINUX_ECLIPSE);
      ec2 = new File(HOME_LINUX_WS);
    }
   if (!ec1.exists()) {
      System.err.println("Can't find bubbles version of eclipse to run");
      throw new Error("No eclipse");
    }
   ec2 = new File(ec2,workspace);

   setupMessageServer(mint);

   String cmd = ec1.getAbsolutePath();
   cmd += " -application edu.brown.cs.bubbles.bedrock.application";
   cmd += " -data " + ec2.getAbsolutePath();
   cmd += " -nosplash";
   cmd += " -vmargs -Dedu.brown.cs.bubbles.MINT=" + mint;
   cmd += " -Xmx16000m";

   IvyLog.logI("LIMBA","RUN: " + cmd);

   try {
      for (int i = 0; i < 250; ++i) {
         try {
            Thread.sleep(1000);
          }
         catch (InterruptedException e) { }
         if (msg_server.pingEclipse()) {
            CommandArgs a1 = new CommandArgs("LEVEL","DEBUG");
            msg_server.sendBubblesMessage("LOGLEVEL",a1,null);
            msg_server.sendBubblesMessage("ENTER",null,null);
            setWorkspace(workspace);
            return;
          }
         if (i == 0) {
            new IvyExec(cmd);
            msg_server.pongEclipse();
          }
       }
    }
   catch (IOException e) {
      IvyLog.logE("LIMBA","Problem with eclipse",e);
    }

   throw new Error("Problem running Eclipse: " + cmd);
}



}       // end of class LimbaMain




/* end of LimbaMain.java */

