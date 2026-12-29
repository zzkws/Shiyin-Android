// API-only test entry. The production site bundles static files separately.
import {serve} from '../../src/site.js';
export default {fetch(request,env){return serve(request,{},env)}};
