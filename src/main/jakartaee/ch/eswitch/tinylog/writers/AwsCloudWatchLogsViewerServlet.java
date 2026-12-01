package ch.eswitch.tinylog.writers;

import jakarta.servlet.ServletConfig;
import software.amazon.awssdk.services.cloudwatchlogs.model.OutputLogEvent;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@WebServlet(
        urlPatterns = { "/awslogviewer" }
)
public class AwsCloudWatchLogsViewerServlet extends HttpServlet
{
    /**
     * Servlet Parameter to disable authentication check. If set to true, not authentication is required to access this servlet. Default is false.
     */
    public static final String PARAMETER_DISABLE_AUTHENTICATION = "DISABLE_AUTHENTICATION";
    boolean disableAuthentication;

    @Override
    public void init(ServletConfig config) throws ServletException {

        super.init(config);

        disableAuthentication = Boolean.parseBoolean(config != null ? config.getInitParameter(PARAMETER_DISABLE_AUTHENTICATION) : Boolean.FALSE.toString());
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException
    {
        doPost(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException
    {
        if (!disableAuthentication && req.getUserPrincipal() == null)
        {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String nextJSP = "/jsp/list-awsstreams.jsp";
        RequestDispatcher dispatcher = getServletContext().getRequestDispatcher(nextJSP);
        List<String> writers = AwsCloudWatchLogsJsonWriter.getAllWriterNames();
        req.setAttribute("writerList", writers);

        List<String> selectedWriters = getSelectedWriters(req.getParameterMap());

        String outputType = req.getParameter("outputType");
        if (outputType != null && outputType.equals("file") && selectedWriters != null && !selectedWriters.isEmpty())
        {
            resp.setContentType("text/plain");
            final ServletOutputStream out = resp.getOutputStream();

            selectedWriters.forEach(writerName -> {
                List<OutputLogEvent> combinedOutputLogEvents = AwsCloudWatchLogsJsonWriter.getCombinedOutputLogEvents(
                        writerName,
                        req.getParameterMap()
                );

                try
                {
                    out.println(String.format("%s (%d log events found)", writerName, combinedOutputLogEvents != null ? combinedOutputLogEvents.size() : 0));
                    if (combinedOutputLogEvents != null && !combinedOutputLogEvents.isEmpty())
                    {
                        combinedOutputLogEvents.forEach(
                                e -> {
                                    try
                                    {
                                        out.print(Util.getFormattedTimestamp(e.timestamp()));
                                        out.print(" ");
                                        out.println(e.message());
                                    }
                                    catch (IOException ex)
                                    {
                                        ex.printStackTrace();
                                    }
                                }
                        );
                    }
                }
                catch (IOException e)
                {
                    e.printStackTrace();
                }
            });
        }
        else
        {
            req.setAttribute("selectedWriters", selectedWriters);
            req.setAttribute("disableAuthentication", disableAuthentication);

            dispatcher.forward(req, resp);
        }
    }

    private List<String> getSelectedWriters(Map<String, String[]> parameterMap)
    {
        return parameterMap.entrySet()
                .stream()
                .filter(p -> (p.getKey().startsWith(AwsCloudWatchLogsJsonWriter.WRITER_PREFIX) && p.getValue() != null && p.getValue().length > 0 && Boolean.parseBoolean(p.getValue()[0])))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }
}
