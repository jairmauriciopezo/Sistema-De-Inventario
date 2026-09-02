package com.inventario.envio;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * US-21: credentials for the WEB channel.
 *
 * <p>They live in the environment and never in the repository. Empty means the
 * channel is not configured, which the queue reports rather than hides.
 */
@ConfigurationProperties(prefix = "inventario.canales.woocommerce")
public class WooCommerceProperties {

    /** Store root, e.g. https://mitienda.pe -- without /wp-json. */
    private String url = "";

    private String consumerKey = "";

    private String consumerSecret = "";

    public boolean completo() {
        return !url.isBlank() && !consumerKey.isBlank() && !consumerSecret.isBlank();
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url == null ? "" : url.trim();
    }

    public String getConsumerKey() {
        return consumerKey;
    }

    public void setConsumerKey(String consumerKey) {
        this.consumerKey = consumerKey == null ? "" : consumerKey.trim();
    }

    public String getConsumerSecret() {
        return consumerSecret;
    }

    public void setConsumerSecret(String consumerSecret) {
        this.consumerSecret = consumerSecret == null ? "" : consumerSecret.trim();
    }
}
