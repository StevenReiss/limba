/********************************************************************************/
/*                                                                              */
/*              LimbaCommandBase.java                                           */
/*                                                                              */
/*      Command implementions for LIMBA                                         */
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
import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.w3c.dom.Element;

import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import edu.brown.cs.ivy.file.IvyFile;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.mint.MintConstants.CommandArgs;
import edu.brown.cs.ivy.xml.IvyXml;
import edu.brown.cs.ivy.xml.IvyXmlWriter;
import edu.brown.cs.limba.specer.SpecerCommand;
import io.github.ollama4j.exceptions.OllamaBaseException;


class LimbaCommandFactory implements LimbaConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private LimbaMain                limba_main;
private Map<String,ChatMemory>   memory_map;


      

/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

LimbaCommandFactory(LimbaMain lm) 
{
   limba_main = lm;
   memory_map = new HashMap<>();
}



LimbaCommand createCommand(Element xml)
{
   String cmd = IvyXml.getAttrString(xml,"DO");
   if (cmd == null) {
      IvyLog.logI("LIMBA","Null command given");
      return null;
    }
   cmd = cmd.toUpperCase();
   
   String prompt = getPrompt(cmd);
   Element pelt = IvyXml.getChild(xml,"PROMPT");
   if (pelt != null) {
      String p1 = IvyXml.getText(pelt);
      if (IvyXml.getAttrBool(pelt,"REPLACE")) {
         prompt = p1;
       }
      else if (p1 != null) {
         prompt += "\n" + p1.trim();
       }
    }
   if (IvyXml.getAttrBool(xml,"NOPROMPT")) {
      prompt = null;
    }
   
   switch (cmd) {
      case "PING" :
         return new CommandPing(xml);
      case "LIST" :
         return new CommandList(xml);
      case "STYLE" :
         return new CommandStyle(xml);
      case "CONTEXT" :
         return new CommandContext(xml);
      case "SETMODEL" :
         return new CommandSetModel(xml);
      case "CLEAR" :
         return new CommandClear(xml);
      case "TRANSCRIPT" :
         return new CommandTranscript(xml);
      case "MESSAGE" :
         return new CommandMessage(xml);
      case "QUERY" :
      case "ASK" :
      case "CLEAN" :
      case "GENERATE" :
      case "SUGGEST" :
      case "EXPLAIN" :
      case "BASEEXPLAIN" :
      case "SAFEQUERY" :
      case "COMPLETE" :
      case "FRAGMENT" :
      case "METHOD" :
      case "FEATURE" :
      case "CHANGE" :
         return new CommandQuery(cmd,prompt,xml);
      case "SPECS1" :
      case "SPECS2" :
      case "SPECS3" :
      case "SPECS4" :
      case "SPECS5" :
      case "SPECS6" :
      case "SPECS7" :
      case "SPECS8" :
      case "SPECS9" :
         return new CommandQuery(cmd,prompt,xml);
      case "SPEC1" :
      case "SPEC2" :
      case "SPEC3" :
      case "SPEC4" :
      case "SPEC5" :
      case "SPEC6" :
      case "SPEC7" :
      case "SPEC8" :
      case "SPEC9" :
         return new CommandSpec(cmd,prompt,xml);
      case "PROJECT" :
         return new CommandProject(xml);
      case "FIND" :
      case "SAFEFIND" :
         return new CommandFind(prompt,xml);
      case "FINDJDOC" :
         return new CommandJdoc(prompt,xml);
      case "TESTS" :
         return new CommandTests(prompt,xml);
      case "SETUPBUBBLES" :
         return new CommandSetupBubbles(xml);
      case "DEBUGREMOVE" :
         return new CommandDebugRemove(xml);
      case "EXIT" :
         limba_main.transcriptEnd();
         System.exit(0);
    }
   
   return null;
}



/********************************************************************************/
/*                                                                              */
/*      Get prompt from resource file                                           */
/*                                                                              */
/********************************************************************************/

private String getPrompt(String cmd)
{
   return limba_main.getPrompt(cmd);
}



/********************************************************************************/
/*                                                                              */
/*      Base for commands                                                       */
/*                                                                              */
/********************************************************************************/

private abstract class CommandBase implements LimbaCommand {
   
   protected String command_id;
   
   CommandBase(Element xml) {
      command_id = IvyXml.getAttrString(xml,"ID");
    }

   @Override public void process(IvyXmlWriter rslt) { 
      boolean retry = true;
      for (int i = 0; retry && i < 10; ++i) {
         retry = false;
         try {
            localProcess(rslt);
          }
         catch (OllamaBaseException e) {
            IvyLog.logE("LIMBA","Problem processinq " + getCommandName(),e);
          }
         catch (HttpTimeoutException e) {
            IvyLog.logE("LIMBA","Timeout processing " + getCommandName(),e);
            retry = true;
          }
         catch (IOException e) {
            IvyLog.logE("LIMBA","I/O Problem processinq query",e);
          }
         catch (InterruptedException e) {
            IvyLog.logE("LIMBA","Command " + getCommandName() + " interrputed",e);
            retry = true;
          }
         catch (Throwable t) {
            IvyLog.logE("LIMBA","Problem with " + getCommandName(),t);
          }
         if (retry) {
            rslt.clear();
          }
       }
    }
   
   protected abstract void localProcess(IvyXmlWriter rslt) throws Exception;
   
}       // end of abstract class CommandBase



/********************************************************************************/
/*                                                                              */
/*      Ping command                                                            */
/*                                                                              */
/********************************************************************************/

private class CommandPing extends CommandBase {  
   
   CommandPing(Element xml) { 
      super(xml);
    }
   
   @Override public String getCommandName()             { return "PING"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      xw.text("PONG");
    }
   
}       // end of inner class CommandPing



/********************************************************************************/
/*                                                                              */
/*      List Models command                                                     */
/*                                                                              */
/********************************************************************************/

private class CommandList extends CommandBase {
   
   CommandList(Element xml) {
      super(xml);
    }
   
   @Override public String getCommandName()             { return "LIST"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      Map<String,LimbaModelType> models = limba_main.listModels();
      for (Map.Entry<String,LimbaModelType> ent : models.entrySet()) {
         xw.begin("MODEL");
         xw.field("TYPE",ent.getValue());
         xw.text(ent.getKey());
         xw.end("MODEL");
       }
    }

}       // end of inner class CommandList



/********************************************************************************/
/*                                                                              */
/*      SETMODEL command                                                        */
/*                                                                              */
/********************************************************************************/

private class CommandSetModel extends CommandBase {
   
   private String model_name;
   
   CommandSetModel(Element xml) {
      super(xml);
      model_name = IvyXml.getTextElement(xml,"MODEL");
      if (model_name != null) model_name = model_name.trim();
    }
   
   @Override public String getCommandName()             { return "SETMODEL"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      if (model_name != null) limba_main.setModel(model_name);
    }
   
}       // end of inner class CommandSetModel



/********************************************************************************/
/*                                                                              */
/*      Context and style commands                                              */
/*                                                                              */
/********************************************************************************/

private class CommandStyle extends CommandBase {
   
   private String style_text;
   
   CommandStyle(Element xml) { 
      super(xml);
      style_text = IvyXml.getTextElement(xml,"STYLE");
    }
   
   @Override public String getCommandName()             { return "STYLE"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      limba_main.setUserStyle(style_text);
    }
   
}       // end of inner class CommandStyle



private class CommandContext extends CommandBase {
   
   private String context_text;
   
   CommandContext(Element xml) { 
      super(xml);
      context_text = IvyXml.getTextElement(xml,"CONTEXT");
    }
   
   @Override public String getCommandName()             { return "CONTEXT"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      limba_main.setUserContext(context_text); 
    }
   
}       // end of inner class CommandContext



private class CommandClear extends CommandBase {
   
   CommandClear(Element xml) {
      super(xml);
    }
   
   @Override public String getCommandName()             { return "CLEAR"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      if (command_id != null) {
        memory_map.remove(command_id);
       }
    }
   
}       // end of inner class CommandClear



/********************************************************************************/
/*                                                                              */
/*      TRANSCRIPT command                                                      */
/*                                                                              */
/********************************************************************************/

private final class CommandTranscript extends CommandBase {

   private String file_name;
   private boolean do_append;
   
   CommandTranscript(Element xml) {
      super(xml);
      file_name = IvyXml.getAttrString(xml,"FILE");
      do_append = IvyXml.getAttrBool(xml,"APPEND");
    }
   
   @Override public String getCommandName()             { return "TRANSCRIPT"; }
   
   @Override public void localProcess(IvyXmlWriter xw) {
      limba_main.transcriptStart(file_name,do_append); 
    }

}       // end of inner class CommadnTranscript



private final class CommandMessage extends CommandBase {

   private String message_text;
   
   CommandMessage(Element xml) {
      super(xml);
      message_text = IvyXml.getTextElement(xml,"MESSAGE");
    }
   
   @Override public String getCommandName()             { return "MESSAGE"; }
    
   @Override public void localProcess(IvyXmlWriter xw) {
      limba_main.transcriptMessage(message_text);
    }
   
}       // end of inner class CommandMessage



/********************************************************************************/
/*                                                                              */
/*      QUERY command                                                           */
/*                                                                              */
/********************************************************************************/

private class CommandQuery extends CommandBase {
   
   protected String programmer_prompt;
   private String command_name;
   protected String query_text;
   private EnumSet<LimbaToolSet> tool_set;
   protected CommandArgs query_context;
   protected boolean no_history;
   protected boolean no_rag;
   protected String limba_model;
   
   CommandQuery(String nm,String prompt,Element xml) {
      super(xml);
      command_name = nm;
      programmer_prompt = prompt;
      query_text = IvyXml.getTextElement(xml,"CONTENTS");
      query_context = null; 
      tool_set = IvyXml.getAttrEnumSet(xml,"TOOLS",
            LimbaToolSet.class,LimbaToolSet.PROJECT,LimbaToolSet.STRUCTURE);
      
      for (Element ctxelt : IvyXml.children(xml,"CONTEXT")) {
         String k = IvyXml.getAttrString(ctxelt,"KEY");
         String v = IvyXml.getAttrString(ctxelt,"VALUE");
         if (v == null) v = IvyXml.getText(ctxelt);
         if (v.trim().startsWith("@")) {
            String fnm = v.trim().substring(1).trim();
            if (!fnm.isBlank()) {
               try {               
                  File f = new File(fnm);
                  v = IvyFile.loadFile(f);
                }
               catch (IOException e) { 
                  IvyLog.logD("LIMBA","Problem loading context file " + fnm);
                  v = "";
                }
             }
          }
         if (k != null && v != null) {
            if (query_context == null) {
               query_context = new CommandArgs(k,v);
             }
            else {
               query_context.put(k,v);
             }
          }
       }
      no_history = IvyXml.getAttrBool(xml,"NOHISTORY");
      no_rag = IvyXml.getAttrBool(xml,"NORAG");
      
      limba_model = null;
      String mdl = IvyXml.getAttrString(xml,"MODEL");
      if (mdl != null && limba_main.checkModel(mdl)) { 
         limba_model = mdl;
       }
     
      IvyLog.logD("LIMBA","Query setup " + nm + " " + tool_set + " " +
            query_context + " " + command_id + " " + limba_model + " " +
            no_history);
    }
   
   @Override public String getCommandName()             { return command_name; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      String cmd = query_text;
      boolean usectx = false;
      if (programmer_prompt != null) {
         if (query_text == null) {
            cmd = programmer_prompt;
          }
         else {         
            cmd = programmer_prompt + "\n\n" + query_text;
          }
         if (!no_rag) usectx = true;
       }
     
      ChatMemory history = null;
      if (command_id != null && !no_history) {
         history = memory_map.get(command_id);
         if (history == null) {
            IvyLog.logD("LIMBA","Create new history for " + command_id);
            history = MessageWindowChatMemory.builder()
               .maxMessages(20)
               .build();
            memory_map.put(command_id,history);
          }
         IvyLog.logD("LIMBA","Use history " + command_id + " " + history);
       } 
       
      String resp = null;
     
      resp = limba_main.askOllamaWithFunctions(cmd,usectx,
            history,tool_set,query_context,limba_model);
      
      xw.cdataElement("RESPONSE",resp);
      LimbaMain.outputFragments(xw,resp);
    }
   
}       // end of inner class CommandQuery



/********************************************************************************/
/*                                                                              */
/*      Specification commands                                                  */
/*                                                                              */
/********************************************************************************/

private class CommandSpec extends CommandQuery {
   
   CommandSpec(String nm,String prompt,Element xml) {
       super(nm,prompt,xml);
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      String cnts = query_text;
      if (programmer_prompt != null) {
         cnts = programmer_prompt + "\n\n" + query_text;
       }
      
      if (query_context == null) {
         query_context = new CommandArgs();
       }
      query_context.putIfAbsent("LARGE",true);
      
      ChatMemory history = null;
      if (command_id != null && !no_history) {
         history = memory_map.get(command_id);
         if (history == null) {
            IvyLog.logD("LIMBA","Create new history for " + command_id);
            history = MessageWindowChatMemory.builder()
                  .maxMessages(20)
                  .build();
            memory_map.put(command_id,history);
          }
         IvyLog.logD("LIMBA","Use history " + command_id + " " + history);
       } 
      
      SpecerCommand scmd = new SpecerCommand(limba_main,
            getCommandName(),cnts,history,
            query_context,limba_model);
      
      scmd.process(xw);
    }
   
}       // end of inner class CommandSpec



/********************************************************************************/
/*                                                                              */
/*      Project command                                                         */
/*                                                                              */
/********************************************************************************/

private class CommandProject extends CommandBase {
   
   private List<String> file_set;
   
   CommandProject(Element xml) {
      super(xml);
      file_set = null;
      for (Element felt : IvyXml.children(xml,"FILE")) {
         if (file_set == null) file_set = new ArrayList<>();
         file_set.add(IvyXml.getText(felt));
       }
    }
   
   @Override public String getCommandName()             { return "PROJECT"; }
   
   @Override public void localProcess(IvyXmlWriter xw) {
      limba_main.setupRag(file_set);
    }
   
}       // end of inner class CommandProject



/********************************************************************************/
/*                                                                              */
/*      Setup BEDROCK for debugging purposes                                    */
/*                                                                              */
/********************************************************************************/

private class CommandSetupBubbles extends CommandBase {
   
   private String workspace_name;
   private String mint_name;
   
   CommandSetupBubbles(Element xml) {
      super(xml);
      workspace_name = IvyXml.getTextElement(xml,"WORKSPACE");
      mint_name = IvyXml.getAttrString(xml,"MINT");
    }
   
   @Override public String getCommandName()             { return "SETUPBUBBLES"; }
  
   @Override public void localProcess(IvyXmlWriter xw) {
      limba_main.setupBedrock(workspace_name,mint_name); 
    }
   
}       // end of inner class CommandSetupBubbles



/********************************************************************************/
/*                                                                              */
/*      FIND (generate and test) commands                                       */
/*                                                                              */
/********************************************************************************/

private class CommandFind extends CommandBase {

   private LimbaFinder limba_finder;
   
   CommandFind(String prompt,Element xml) {
      super(xml);
      limba_finder = new LimbaFinder(limba_main,prompt,xml); 
    }
   
   @Override public String getCommandName()             { return "FIND"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      limba_finder.process(xw);   
    }
   
}       // end of inner class CommandFind



/********************************************************************************/
/*                                                                              */
/*      FINDJDOC command to find JavaDoc                                        */
/*                                                                              */
/********************************************************************************/

private class CommandJdoc extends CommandBase {

   private String use_prompt;
   private LimbaJdocer limba_jdocer;
   
   CommandJdoc(String prompt,Element xml) {
      super(xml);
      use_prompt = prompt;
      limba_jdocer = new LimbaJdocer(limba_main,use_prompt,xml);  
    }
   
   @Override public String getCommandName()             { return "FINDJDOC"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      limba_jdocer.process(xw);   
    }
   
}       // end of inner class CommandJdoc



/********************************************************************************/
/*                                                                              */
/*      TESTS command to find test cases                                        */
/*                                                                              */
/********************************************************************************/

private class CommandTests extends CommandBase {
   
   private String use_prompt;
   private LimbaTestGenerator test_gen;
   
   CommandTests(String prompt,Element xml) {
      super(xml);
      use_prompt = prompt;
      test_gen = new LimbaTestGenerator(limba_main,use_prompt,xml);  
    }
   
   @Override public String getCommandName()             { return "TESTS"; }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      test_gen.process(xw);  
    }
   
}       // end of inner class CommandTests



/********************************************************************************/
/*                                                                              */
/*      DEBUG REMOVE command to clean up unneeded contexts                      */
/*                                                                              */
/********************************************************************************/

private class CommandDebugRemove extends CommandBase {
 
   private String debug_id;
   
   CommandDebugRemove(Element xml) {
      super(xml);
      debug_id = IvyXml.getAttrString(xml,"DEBUGID");
    }
   
   @Override public String getCommandName()             { return "DEBUGREMOVE"; }
   
   @Override public void localProcess(IvyXmlWriter xw) { 
      limba_main.removeDebugContext(debug_id);
      memory_map.remove(debug_id);
    }

}




}       // end of class LimbaCommandFacotry




/* end of LimbaCommandBase.java */

